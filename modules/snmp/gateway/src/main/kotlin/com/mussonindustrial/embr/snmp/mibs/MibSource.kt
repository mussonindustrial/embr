package com.mussonindustrial.embr.snmp.mibs

import java.nio.charset.StandardCharsets
import java.nio.file.Path
import kotlin.io.path.readText

sealed class MibSource(val id: String) {

    abstract val isBundled: Boolean

    abstract fun read(): String

    class FileSource(val file: Path, folder: Path) : MibSource(folder.relativize(file).toString()) {
        override val isBundled = false

        override fun read(): String = file.readText(StandardCharsets.ISO_8859_1)
    }

    class Bundled(private val name: String) : MibSource("$BUNDLED_PREFIX$name") {
        override val isBundled = true

        override fun read(): String =
            Bundled::class
                .java
                .getResource("$FOLDER$name.mib")!!
                .readBytes()
                .toString(StandardCharsets.ISO_8859_1)
    }

    class Text(id: String, private val text: String) : MibSource(id) {
        override val isBundled = false

        override fun read(): String = text
    }

    companion object {
        const val BUNDLED_PREFIX = "bundled:"
        private const val FOLDER = "ietf/"

        val bundledFingerprint: String by lazy {
            bundled
                .joinToString("\n") { "${it.id}:${it.read().hashCode()}" }
                .hashCode()
                .toString(16)
        }

        val bundled: List<MibSource> by lazy {
            Bundled::class
                .java
                .getResource("${FOLDER}index.txt")!!
                .readText()
                .lines()
                .filter { it.isNotBlank() }
                .map { Bundled(it.trim()) }
        }
    }
}
