package com.mussonindustrial.ignition.embr.periscope.component

import com.inductiveautomation.ignition.common.execution.ExecutionManager
import com.inductiveautomation.ignition.common.execution.impl.BasicExecutionEngine
import com.inductiveautomation.ignition.common.gson.JsonObject
import com.inductiveautomation.ignition.common.jsonschema.JsonSchema
import com.inductiveautomation.ignition.common.model.ApplicationScope
import com.inductiveautomation.ignition.common.resourcecollection.ChangeOperation
import com.inductiveautomation.ignition.common.resourcecollection.ResourceFilter
import com.inductiveautomation.ignition.common.resourcecollection.ResourceListener
import com.inductiveautomation.ignition.common.resourcecollection.ResourcePath
import com.inductiveautomation.ignition.designer.model.DesignerContext
import com.inductiveautomation.perspective.common.api.ComponentDescriptor
import com.inductiveautomation.perspective.common.api.ComponentEventDescriptor
import com.inductiveautomation.perspective.common.api.ExtensionFunctionDescriptor
import com.inductiveautomation.perspective.designer.DesignerComponentRegistry
import com.inductiveautomation.perspective.designer.api.PerspectiveDesignerInterface
import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.mussonindustrial.embr.common.reflect.getSuperPrivateProperty
import com.mussonindustrial.embr.perspective.designer.icons.PerspectiveIcons
import com.mussonindustrial.ignition.embr.periscope.i18n
import com.mussonindustrial.ignition.embr.periscope.icons.PeriscopeIcons
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResource
import com.mussonindustrial.ignition.embr.periscope.resources.ComponentAttributes
import com.mussonindustrial.ignition.embr.periscope.resources.findComponentOwners
import com.mussonindustrial.ignition.embr.periscope.resources.findComponentResources
import com.mussonindustrial.ignition.embr.periscope.resources.language.ComponentDefinition
import com.mussonindustrial.ignition.embr.periscope.resources.language.ComponentFailure
import com.mussonindustrial.ignition.embr.periscope.resources.language.ComponentsResult
import com.mussonindustrial.ignition.embr.periscope.resources.language.TypeScriptWorkspace
import com.mussonindustrial.ignition.embr.periscope.resources.pathString
import java.util.Optional
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.swing.Icon
import javax.swing.SwingUtilities.invokeLater
import kotlin.jvm.optionals.getOrNull

class ReactComponentRegistry(
    private val context: DesignerContext,
    private val perspectiveDesignerInterface: PerspectiveDesignerInterface,
    private val workspace: TypeScriptWorkspace,
    private val perspectiveIcons: PerspectiveIcons,
) {

    companion object {
        private const val THREAD_NAME = "embr-periscope-components"
        private const val SETTLE_WAIT_MS = 250L
        private const val RETRY_WAIT_MS = 2000L
        private const val MAX_FAILED_LOADS = 3
        private const val EVALUATE_WAIT_SECONDS = 20L
        private const val ICON_SIZE = 16
    }

    private val logger = this.getLoggerEx()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val executionManager: ExecutionManager = BasicExecutionEngine(1, THREAD_NAME)

    private val resourceListener =
        object : ResourceListener {
            override fun resourcesCreated(
                projectName: String,
                changes: List<ChangeOperation.CreateResourceOperation>,
            ) {
                resourcesChanged()
            }

            override fun resourcesModified(
                projectName: String,
                changes: List<ChangeOperation.ModifyResourceOperation>,
            ) {
                resourcesChanged()
            }

            override fun resourcesDeleted(
                projectName: String,
                changes: List<ChangeOperation.DeleteResourceOperation>,
            ) {
                resourcesChanged()
            }

            override fun getResourceFilter(): ResourceFilter {
                return ResourceFilter(
                    ApplicationScope.ALL,
                    listOf(ReactComponents.VIEWS, ClientResource.type),
                )
            }
        }

    private val workspaceListener: (String) -> Unit = { path ->
        val isEdit = path != TypeScriptWorkspace.ALL_PATHS
        if (isEdit) {
            failedLoads.set(0)
        }
        scheduleLoad(SETTLE_WAIT_MS)
    }

    private val stopped = AtomicBoolean(false)
    private val scheduledLoad = AtomicReference<ScheduledFuture<*>?>()
    private val scheduledScan = AtomicReference<ScheduledFuture<*>?>()
    private val failedLoads = AtomicInteger()

    private var loadedRevision: Int? = null
    private var reportedFailures: List<ComponentFailure>? = null
    private var definitions = emptyList<ComponentDefinition>()

    private var registeredComponentsById = emptyMap<String, ComponentInfo?>()
    private var usedComponentIds = emptySet<String>()

    var components: List<ComponentInfo> = emptyList()
        private set

    fun startup() {
        context.project?.addResourceListener(resourceListener)
        scheduleUsedComponentIds()

        workspace.addChangeListener(workspaceListener)
        scheduleLoad(SETTLE_WAIT_MS)
    }

    fun shutdown() {
        context.project?.removeResourceListener(resourceListener)
        workspace.removeChangeListener(workspaceListener)
        stopped.set(true)
        executionManager.shutdown()

        invokeLater {
            usedComponentIds = emptySet()
            updateComponents(emptyList())
        }
    }

    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    private fun schedule(task: () -> Unit, delayMs: Long): ScheduledFuture<*>? {
        return try {
            executionManager.executeOnce(task, delayMs, TimeUnit.MILLISECONDS)
        } catch (e: RejectedExecutionException) {
            null
        }
    }

    private fun scheduleLoad(delayMs: Long) {
        scheduledLoad.getAndSet(schedule(::loadComponents, delayMs))?.cancel(false)
    }

    private fun scheduleUsedComponentIds() {
        scheduledScan.getAndSet(schedule(::loadUsedComponentIds, SETTLE_WAIT_MS))?.cancel(false)
    }

    private fun resourcesChanged() {
        failedLoads.set(0)
        scheduleUsedComponentIds()
        scheduleLoad(SETTLE_WAIT_MS)
    }

    private fun loadUsedComponentIds() {
        val usedIds = findUsedComponentIds()

        invokeLater {
            if (stopped.get()) {
                return@invokeLater
            }
            usedComponentIds = usedIds
            registerComponents()
        }
    }

    private fun findUsedComponentIds(): Set<String> {
        val views = context.project?.getResourcesOfType(ReactComponents.VIEWS).orEmpty()
        return views
            .flatMap { view ->
                val viewJson =
                    view.getData(ReactComponents.VIEW_FILE).getOrNull()?.bytesAsString.orEmpty()
                ReactComponents.findUsedComponents(viewJson)
            }
            .toSet()
    }

    private fun loadComponents() {
        if (failedLoads.get() >= MAX_FAILED_LOADS) {
            return
        }

        val result = describeComponents()
        if (result == null) {
            retryOrWaitForChange()
            return
        }
        failedLoads.set(0)

        result.components?.let {
            definitions = it
            reportFailures(result.failures.orEmpty())
            loadedRevision = result.revision
        }
        val loadedComponents = readComponents(definitions)

        invokeLater {
            if (stopped.get()) {
                return@invokeLater
            }
            updateComponents(loadedComponents)
        }
    }

    private fun readComponents(definitions: List<ComponentDefinition>): List<ComponentInfo> {
        val attributesByPath = findComponentAttributes()
        val identified =
            definitions
                .sortedBy { it.path }
                .mapNotNull { definition ->
                    attributesByPath[definition.path]
                        ?.takeIf { it.hasValidId }
                        ?.let { definition to it }
                }

        val ownersById =
            findComponentOwners(attributesByPath.mapValues { (_, attributes) -> attributes.id })
        return identified.map { (definition, attributes) ->
            val ownerPath = ownersById.getValue(attributes.id)
            val icon = definition.icon?.let(::findIcon)
            ComponentInfo(
                attributes,
                definition,
                icon ?: PeriscopeIcons.component,
                readDiagnostics(definition, attributes, ownerPath, icon),
                ownsId = ownerPath == definition.path,
            )
        }
    }

    private fun readDiagnostics(
        definition: ComponentDefinition,
        attributes: ComponentAttributes,
        ownerPath: String,
        icon: Icon?,
    ): List<String> {
        val diagnostics = definition.diagnostics.orEmpty().toMutableList()
        if (ownerPath != definition.path) {
            diagnostics += i18n("component.error.duplicateId", attributes.id, ownerPath)
        }
        if (definition.icon != null && icon == null) {
            diagnostics += i18n("palette.error.iconNotFound", definition.icon)
        }
        return diagnostics
    }

    private fun findIcon(path: String): Icon? {
        return perspectiveIcons.find(path, ICON_SIZE)
    }

    fun findPalettePaths(except: ResourcePath): List<List<String>> {
        return findOtherComponentAttributes(except)
            .values
            .map { it.paletteFolders }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun findPathOfId(id: String, except: ResourcePath): String? {
        return findOtherComponentAttributes(except).entries.find { it.value.id == id }?.key
    }

    private fun findOtherComponentAttributes(
        except: ResourcePath,
    ): Map<String, ComponentAttributes> {
        return findComponentAttributes() - except.pathString
    }

    private fun findComponentAttributes(): Map<String, ComponentAttributes> {
        return context.findComponentResources().associate {
            it.resourcePath.pathString to ComponentAttributes.fromResource(it)
        }
    }

    private fun describeComponents(): ComponentsResult? {
        return try {
            workspace.service
                .describeComponents(loadedRevision)
                .get(EVALUATE_WAIT_SECONDS, TimeUnit.SECONDS)
        } catch (e: Exception) {
            logger.debug("Failed to describe components.", e)
            val didNotAnswer = e is TimeoutException || e.cause is TimeoutException
            if (didNotAnswer) {
                failedLoads.set(MAX_FAILED_LOADS - 1)
            }
            null
        }
    }

    private fun retryOrWaitForChange() {
        if (failedLoads.incrementAndGet() < MAX_FAILED_LOADS) {
            scheduleLoad(RETRY_WAIT_MS)
            return
        }

        logger.warn(
            "React Components failed to load. They load again when a client resource changes.",
        )
    }

    private fun reportFailures(failures: List<ComponentFailure>) {
        if (failures == reportedFailures) {
            return
        }
        reportedFailures = failures

        failures.forEach {
            logger.warn("Failed to evaluate client resource '${it.path}': ${it.message}")
        }
        workspace.notifyEvaluated()
    }

    private fun updateComponents(loadedComponents: List<ComponentInfo>) {
        val changed = loadedComponents != components
        components = loadedComponents
        registerComponents()

        if (changed) {
            listeners.forEach { it() }
        }
    }

    private fun registerComponents() {
        val registry = perspectiveDesignerInterface.designerComponentRegistry
        val reactComponents = components.filter { it.ownsId }.associateBy { it.id }
        val missingComponents = (usedComponentIds - reactComponents.keys).associateWith { null }
        val wantedComponents: Map<String, ComponentInfo?> = missingComponents + reactComponents

        val changes = mutableListOf<() -> Unit>()
        registeredComponentsById.changedFrom(wantedComponents).keys.forEach { id ->
            changes += { registry.removeComponent(ReactComponents.getType(id)) }
        }
        wantedComponents.changedFrom(registeredComponentsById).forEach { (id, info) ->
            changes += { registerComponent(registry, id, info) }
        }

        registeredComponentsById = wantedComponents
        if (changes.isEmpty()) {
            return
        }

        applyChangesWithOneNotification(registry, changes)
        context.frame.repaint()
    }

    private fun registerComponent(
        registry: DesignerComponentRegistry,
        id: String,
        info: ComponentInfo?,
    ) {
        try {
            registry.registerComponent(createDescriptor(id, info))
        } catch (e: Exception) {
            logger.warn("Failed to register React Component '$id'.", e)
        }
    }

    private fun Map<String, ComponentInfo?>.changedFrom(
        other: Map<String, ComponentInfo?>,
    ): Map<String, ComponentInfo?> {
        return filter { (id, info) -> !other.containsKey(id) || other[id] != info }
    }

    private fun applyChangesWithOneNotification(
        registry: DesignerComponentRegistry,
        changes: List<() -> Unit>,
    ) {
        val registryListeners = findRegistryListeners(registry)
        if (registryListeners == null) {
            changes.forEach { it() }
            return
        }

        val heldListeners = registryListeners.toList()
        registryListeners.clear()
        try {
            changes.dropLast(1).forEach { it() }
        } finally {
            registryListeners.addAll(heldListeners)
        }
        changes.last()()
    }

    private fun findRegistryListeners(
        registry: DesignerComponentRegistry,
    ): MutableCollection<Any>? {
        return try {
            @Suppress("UNCHECKED_CAST")
            registry.getSuperPrivateProperty("listeners") as MutableCollection<Any>
        } catch (e: Exception) {
            null
        }
    }

    private fun createDescriptor(id: String, info: ComponentInfo?): ComponentDescriptor {
        if (info == null) {
            return IconComponentDescriptor(
                ReactComponents.createDescriptor(id),
                PeriscopeIcons.unknownComponent,
            )
        }

        return IconComponentDescriptor(createDefinedDescriptor(info), info.icon)
    }

    private fun createDefinedDescriptor(info: ComponentInfo): ComponentDescriptor {
        val events =
            info.definition.events.orEmpty().map {
                ComponentEventDescriptor(it.name, it.description.orEmpty(), parseSchema(it.schema))
            }

        return ReactComponents.createDescriptor(
            info.id,
            info.name,
            parseSchema(info.definition.schema),
            info.definition.defaults,
            events,
            info.definition.position?.let(::parseSchema),
        )
    }

    private fun parseSchema(json: JsonObject): JsonSchema {
        return ReactComponents.createSchema(json.toString())
    }

    private class IconComponentDescriptor(
        private val descriptor: ComponentDescriptor,
        private val icon: Icon,
    ) : ComponentDescriptor by descriptor {

        override fun childPositionSchema(): JsonSchema? {
            return descriptor.childPositionSchema()
        }

        override fun events(): Collection<ComponentEventDescriptor?> {
            return descriptor.events()
        }

        override fun extensionFunctions(): Collection<ExtensionFunctionDescriptor?> {
            return descriptor.extensionFunctions()
        }

        override fun getInitialProps(variantId: String?): JsonObject? {
            return descriptor.getInitialProps(variantId)
        }

        override fun getIcon(): Optional<Icon> {
            return Optional.of(icon)
        }
    }
}
