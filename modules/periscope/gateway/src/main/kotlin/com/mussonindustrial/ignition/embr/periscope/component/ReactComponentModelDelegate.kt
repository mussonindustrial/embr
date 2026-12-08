package com.mussonindustrial.ignition.embr.periscope.component

import com.inductiveautomation.ignition.common.gson.JsonObject
import com.inductiveautomation.perspective.gateway.api.Component
import com.inductiveautomation.perspective.gateway.api.ComponentModelDelegate
import com.inductiveautomation.perspective.gateway.messages.EventFiredMsg
import com.inductiveautomation.perspective.gateway.model.ComponentModel
import com.mussonindustrial.embr.perspective.gateway.component.JavaScriptProxyableComponentModelDelegate
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResourceSnapshotManager
import java.util.AbstractSet
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.python.core.Py
import org.python.core.PyObject

class ReactComponentModelDelegate(
    component: Component,
    private val defaultsManager: ReactComponentDefaultsManager,
    private val snapshotManager: ClientResourceSnapshotManager,
) : JavaScriptProxyableComponentModelDelegate(component) {

    companion object {
        private val callableMethods by lazy {
            ComponentModelDelegate::class.java.getDeclaredField("scriptCallableMethods").apply {
                isAccessible = true
            }
        }
        private val callFailureReported = AtomicBoolean(false)
        private val JAVASCRIPT_PROXY_MESSAGES =
            setOf(
                JavaScriptProxyableComponentModelDelegate.MESSAGE_RESOLVE,
                JavaScriptProxyableComponentModelDelegate.MESSAGE_ERROR,
            )
    }

    private val session = component.session
    private val queue = session.queue()
    private val instance = AtomicReference<ReactComponentDelegateInstance?>()
    private val started = AtomicBoolean(false)
    private val scriptsListener: () -> Unit = {
        if (instance.get() != null || findScript() != null) {
            queue.submit { restartDelegate() }
        }
    }

    init {
        defaultsManager.fillProps(component)
        letScriptsCallDelegateMethods()
    }

    override fun onStartup() {
        component.mdc { log.debugf("Startup") }
        defaultsManager.fillPositions(component)
        snapshotManager.addListener(session.projectName, scriptsListener)
        started.set(true)
        startupDelegate()
    }

    override fun onShutdown() {
        component.mdc { log.debugf("Shutdown") }
        snapshotManager.removeListener(session.projectName, scriptsListener)
        started.set(false)
        shutdownDelegate()
    }

    override fun handleEvent(message: EventFiredMsg) {
        component.mdc { log.tracef("Received '%s' component message.", message.eventName) }
        if (message.eventName in JAVASCRIPT_PROXY_MESSAGES) {
            super.handleEvent(message)
            return
        }

        instance.get()?.handleEvent(message.eventName, message.event ?: JsonObject())
    }

    private fun findScript(): ReactComponentDelegateScript? {
        val snapshot = snapshotManager.find(session.projectName) ?: return null
        return snapshot.delegateScriptsByComponent[ReactComponents.getId(component.type)]
    }

    private fun startupDelegate() {
        val script = findScript() ?: return
        val created = ReactComponentDelegateInstance(component as ComponentModel, script)
        instance.set(created)
        created.startup()
    }

    private fun shutdownDelegate() {
        instance.getAndSet(null)?.shutdown()
    }

    private fun restartDelegate() {
        if (!started.get()) {
            return
        }

        shutdownDelegate()
        startupDelegate()
    }

    private fun letScriptsCallDelegateMethods() {
        try {
            @Suppress("UNCHECKED_CAST") val builtIn = callableMethods.get(this) as Set<String>
            callableMethods.set(this, BuiltInAndDelegateMethods(builtIn))
        } catch (e: Exception) {
            if (callFailureReported.compareAndSet(false, true)) {
                log.error("Scripts cannot call React Component delegate methods directly.", e)
            }
        }
    }

    private inner class BuiltInAndDelegateMethods(private val builtIn: Set<String>) :
        AbstractSet<String>() {
        override val size: Int
            get() = builtIn.size

        override fun iterator(): MutableIterator<String> {
            return builtIn.toMutableSet().iterator()
        }

        override fun contains(element: String): Boolean {
            return element in builtIn || findScriptCallable(element) != null
        }
    }

    @Suppress("FunctionName")
    fun __getattr__(name: String): PyObject {
        return findScriptCallable(name) ?: throw Py.AttributeError(name)
    }

    private fun findScriptCallable(name: String): PyObject? {
        return instance.get()?.findScriptCallable(name)
    }
}
