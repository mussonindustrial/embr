package com.mussonindustrial.embr.reference

import java.io.File
import java.util.jar.JarFile

private const val CLASS_SUFFIX = ".class"

fun listClassNames(moduleJars: List<File>): List<String> = moduleJars.flatMap { jar ->
    JarFile(jar).use { file ->
        file
            .entries()
            .asSequence()
            .map { it.name }
            .filter { it.endsWith(CLASS_SUFFIX) && !it.contains('-') }
            .map { it.removeSuffix(CLASS_SUFFIX).replace('/', '.') }
            .toList()
    }
}
