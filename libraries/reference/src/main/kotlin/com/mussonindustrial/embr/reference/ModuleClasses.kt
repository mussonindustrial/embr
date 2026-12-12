package com.mussonindustrial.embr.reference

import java.io.File
import java.util.jar.JarFile

private const val CLASS_SUFFIX = ".class"
private val DESCRIPTOR_CLASSES = setOf("module-info.class", "package-info.class")

fun File.listClassNames(): List<String> {
    JarFile(this).use { jar ->
        return jar.entries()
            .asSequence()
            .map { it.name }
            .filter { it.isLoadableClass() }
            .map { it.removeSuffix(CLASS_SUFFIX).replace('/', '.') }
            .toList()
    }
}

private fun String.isLoadableClass(): Boolean {
    return this.endsWith(CLASS_SUFFIX) && DESCRIPTOR_CLASSES.none { this.endsWith(it) }
}
