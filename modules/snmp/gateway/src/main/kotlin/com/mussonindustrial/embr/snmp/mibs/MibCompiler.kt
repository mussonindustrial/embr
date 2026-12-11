package com.mussonindustrial.embr.snmp.mibs

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.io.path.isHidden
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.streams.toList

object MibCompiler {

    fun compile(
        sources: List<MibSource>,
        output: OutputStream,
        fingerprint: String = "",
        includeBundled: Boolean = true,
    ) {
        val all = (if (includeBundled) MibSource.bundled else emptyList()) + sources
        val link = link(all)
        val writer = MibCatalogWriter(output, link.objectCount)
        writeObjects(writer, link, all.associateBy { it.id })
        writer.finish(link, fingerprint)
    }

    fun compileInMemory(sources: List<MibSource>, includeBundled: Boolean = true): MibIndex {
        val bytes = ByteArrayOutputStream()
        compile(sources, bytes, includeBundled = includeBundled)
        return MibIndex(MibCatalog(ByteBuffer.wrap(bytes.toByteArray())))
    }

    fun open(file: Path): MibIndex =
        FileChannel.open(file, StandardOpenOption.READ).use { channel ->
            MibIndex(MibCatalog(channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())))
        }

    fun sourcesIn(folder: Path): List<MibSource> {
        if (!Files.isDirectory(folder)) return emptyList()
        return Files.walk(folder).use { paths ->
            paths
                .filter { it.isRegularFile() && !it.name.startsWith(".") && !it.isHidden() }
                .sorted()
                .toList()
                .map { MibSource.FileSource(it, folder) }
        }
    }

    fun link(sources: List<MibSource>): MibLink {
        val linker = MibLinker()
        sources.forEach { source ->
            parse(source, keepsDescriptions = false, linker)?.let { linker.add(it) }
        }
        return linker.link()
    }

    private fun writeObjects(
        writer: MibCatalogWriter,
        link: MibLink,
        sources: Map<String, MibSource>,
    ) {
        (0 until link.objectCount)
            .groupBy { link.moduleOf(it).source }
            .forEach { (sourceId, positions) ->
                val details = sources[sourceId]?.let { detailsIn(it) }.orEmpty()
                positions.forEach { position ->
                    val value = details[link.moduleOf(position).name]?.get(link.nameOf(position))
                    writer.writeObject(position, link.objectAt(position, value))
                }
            }
    }

    private fun detailsIn(source: MibSource): Map<String, Map<String, MibDefinition.Value>> {
        val parsed = parse(source, keepsDescriptions = true, null) ?: return emptyMap()
        return parsed.modules.associate { module ->
            module.name to module.values.associateBy { it.name }
        }
    }

    private fun parse(
        source: MibSource,
        keepsDescriptions: Boolean,
        linker: MibLinker?,
    ): MibParser.Result? =
        try {
            MibParser(source.read(), source.id, keepsDescriptions).parse()
        } catch (e: Exception) {
            linker?.addProblem(MibProblem(source.id, 0, "Could not read the file: ${e.message}"))
            null
        }
}
