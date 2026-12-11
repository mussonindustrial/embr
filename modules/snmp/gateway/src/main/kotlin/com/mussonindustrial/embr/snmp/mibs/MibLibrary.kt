package com.mussonindustrial.embr.snmp.mibs

import com.inductiveautomation.ignition.common.util.LoggerEx
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.io.path.deleteIfExists
import kotlin.io.path.fileSize
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.outputStream
import kotlin.system.measureTimeMillis

class MibLibrary(val folder: Path, private val catalogFolder: Path, logger: LoggerEx) {

    private val logger = logger.createSubLogger(MibLibrary::class.java)
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val executor = Executors.newSingleThreadScheduledExecutor {
        Thread(it, "embr-snmp-mibs").apply { isDaemon = true }
    }
    private var lastSeenFingerprint: String? = null
    private var failedFingerprint: String? = null

    @Volatile
    var index: MibIndex = MibIndex.EMPTY
        private set

    fun addListener(listener: Listener) {
        listeners += listener
    }

    fun removeListener(listener: Listener) {
        listeners -= listener
    }

    fun startup() {
        executor.scheduleWithFixedDelay(::reloadIfChanged, 0, POLL_SECONDS, TimeUnit.SECONDS)
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    @Synchronized
    fun reloadIfChanged() {
        try {
            Files.createDirectories(folder)
            Files.createDirectories(catalogFolder)
            val sources = MibCompiler.sourcesIn(folder)
            val fingerprint = fingerprintOf(sources)
            if (fingerprint == index.fingerprint || fingerprint == failedFingerprint) return
            val existing = existingCatalog(fingerprint)
            if (existing != null) return use(existing)
            if (!isSettled(fingerprint)) return
            attempt(fingerprint) { use(compile(sources, fingerprint)) }
        } catch (e: Exception) {
            logger.warn("Could not load the MIBs in $folder.", e)
        }
    }

    private fun isSettled(fingerprint: String): Boolean {
        val settled = index === MibIndex.EMPTY || fingerprint == lastSeenFingerprint
        lastSeenFingerprint = fingerprint
        return settled
    }

    private fun attempt(fingerprint: String, load: () -> Unit) {
        try {
            load()
        } catch (e: OutOfMemoryError) {
            failedFingerprint = fingerprint
            logger.error(
                "Not enough memory to compile the MIBs in $folder; still using the previous MIBs. " +
                    "Remove MIB files or give the gateway more memory.",
            )
        }
    }

    private fun existingCatalog(fingerprint: String): Pair<Path, MibIndex>? =
        catalogs()
            .firstNotNullOfOrNull { file ->
                runCatching { MibCompiler.open(file) }
                    .getOrNull()
                    ?.takeIf { it.fingerprint == fingerprint }
                    ?.let { file to it }
            }
            ?.also { logger.info("Opened the MIB catalog for $folder: ${summaryOf(it.second)}.") }

    private fun compile(sources: List<MibSource>, fingerprint: String): Pair<Path, MibIndex> {
        val file = catalogFolder.resolve("mibs-${System.currentTimeMillis()}$EXTENSION")
        val partial = catalogFolder.resolve(file.name + PARTIAL)
        val millis = measureTimeMillis {
            try {
                partial.outputStream().use { MibCompiler.compile(sources, it, fingerprint) }
                Files.move(partial, file, StandardCopyOption.ATOMIC_MOVE)
            } finally {
                partial.deleteIfExists()
            }
        }
        val compiled = MibCompiler.open(file)
        logger.info("Compiled the MIBs in $folder in $millis ms: ${summaryOf(compiled)}.")
        compiled.problems.take(MAX_LOGGED_PROBLEMS).forEach { logger.info("MIB problem: $it") }
        if (compiled.problems.size > MAX_LOGGED_PROBLEMS) {
            logger.info("MIB problem: and ${compiled.problems.size - MAX_LOGGED_PROBLEMS} more.")
        }
        return file to compiled
    }

    private fun use(catalog: Pair<Path, MibIndex>) {
        val (file, next) = catalog
        index = next
        listeners.forEach { it.onMibsChanged(next) }
        catalogs().filter { it != file }.forEach { runCatching { it.deleteIfExists() } }
    }

    private fun catalogs(): List<Path> =
        catalogFolder.listDirectoryEntries("*$EXTENSION").sortedByDescending { it.name }

    private fun summaryOf(index: MibIndex): String =
        "${index.modules.size} modules, ${index.size} objects, ${index.problems.size} problems"

    private fun fingerprintOf(sources: List<MibSource>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("${MibCatalog.VERSION}:${MibSource.bundledFingerprint}".toByteArray())
        sources.filterIsInstance<MibSource.FileSource>().forEach {
            digest.update(
                "${it.id}:${it.file.fileSize()}:${it.file.getLastModifiedTime().toMillis()}\n"
                    .toByteArray(),
            )
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    interface Listener {
        fun onMibsChanged(index: MibIndex)
    }

    private companion object {
        const val POLL_SECONDS = 10L
        const val MAX_LOGGED_PROBLEMS = 100
        const val EXTENSION = ".catalog"
        const val PARTIAL = ".partial"
    }
}
