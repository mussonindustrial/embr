package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.common.cache.LruCache
import com.mussonindustrial.embr.snmp.model.Oid

class MibIndex(private val catalog: MibCatalog) {

    private val decoded = LruCache<Int, MibObject>(CACHE_CAPACITY)

    val size: Int
        get() = catalog.objectCount

    val modules: List<String> by lazy { catalog.modules.map { it.first } }

    val problems: List<MibProblem> by lazy { catalog.problems }

    val fingerprint: String
        get() = catalog.fingerprint

    fun objectAt(oid: Oid): MibObject? =
        catalog.findObject(oid)?.let { position ->
            decoded.getOrPut(position) { catalog.objectAt(position) }
        }

    fun nearest(oid: Oid): Match? {
        var candidate = oid
        while (true) {
            objectAt(candidate)?.let {
                return Match(it, oid.arcsAfter(candidate))
            }
            if (candidate.isRoot) return null
            candidate = candidate.parent
        }
    }

    fun symbolicName(oid: Oid): String? = nearest(oid)?.symbolicName

    fun definitionOf(instance: Oid): MibObject? =
        nearest(instance)
            ?.takeIf { !it.instance.isRoot && it.mibObject.kind in VALUE_KINDS }
            ?.mibObject

    fun describedBy(oid: Oid): MibObject? =
        nearest(oid)?.takeIf { it.instance.isRoot || it.mibObject.kind in VALUE_KINDS }?.mibObject

    fun resolve(text: String): Resolution {
        val trimmed = text.trim()
        if (Oid.isOid(trimmed)) return Resolution.Resolved(Oid.parse(trimmed))
        val module = trimmed.substringBefore(MibObject.SEPARATOR, "").takeIf { it.isNotEmpty() }
        val symbol = trimmed.substringAfter(MibObject.SEPARATOR)
        val name = symbol.substringBefore(".")
        val instance = symbol.substringAfter(".", "")
        if (instance.isNotEmpty() && !Oid.isOid(instance)) {
            return Resolution.Unknown("'$instance' in '$trimmed' is not a numeric instance.")
        }
        val suffix = if (instance.isEmpty()) Oid.ROOT else Oid.parse(instance)
        val names = catalog.namesCalled(name)
        val base =
            if (module != null) {
                names.firstOrNull { it.module == module }?.oid
                    ?: return Resolution.Unknown(
                        "No loaded MIB defines $module${MibObject.SEPARATOR}$name.",
                    )
            } else {
                unqualified(name, names)
                    ?: return when {
                        names.isEmpty() -> Resolution.Unknown("No loaded MIB defines '$name'.")
                        else ->
                            Resolution.Ambiguous(name, names.map { it.qualifiedName }.distinct())
                    }
            }
        return Resolution.Resolved(base.extendedBy(suffix))
    }

    private fun unqualified(name: String, names: List<MibName>): Oid? {
        names
            .map { it.oid }
            .distinct()
            .singleOrNull()
            ?.let {
                return it
            }
        return names.filter { it.isStandard }.map { it.oid }.distinct().singleOrNull()
    }

    data class Match(val mibObject: MibObject, val instance: Oid) {
        val symbolicName: String
            get() =
                if (instance.isRoot) mibObject.qualifiedName
                else "${mibObject.qualifiedName}.${instance.numeric}"

        val displayName: String
            get() =
                if (instance.isRoot || isScalarInstance) mibObject.name
                else "${mibObject.name}.${instance.numeric}"

        private val isScalarInstance: Boolean
            get() = mibObject.kind == MibObject.Kind.SCALAR && instance == SCALAR_INSTANCE
    }

    sealed interface Resolution {
        data class Resolved(val oid: Oid) : Resolution

        data class Unknown(val reason: String) : Resolution

        data class Ambiguous(val name: String, val candidates: List<String>) : Resolution
    }

    companion object {
        private const val CACHE_CAPACITY = 20_000
        private val SCALAR_INSTANCE = Oid.parse("0")
        private val VALUE_KINDS = setOf(MibObject.Kind.SCALAR, MibObject.Kind.COLUMN)

        val EMPTY: MibIndex by lazy {
            MibCompiler.compileInMemory(emptyList(), includeBundled = false)
        }
    }
}
