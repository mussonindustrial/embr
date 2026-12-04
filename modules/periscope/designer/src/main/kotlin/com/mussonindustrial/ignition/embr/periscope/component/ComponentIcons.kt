package com.mussonindustrial.ignition.embr.periscope.component

import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.mussonindustrial.embr.perspective.designer.reflect.IconPickerSprites
import java.awt.image.BufferedImage
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList

object ComponentIcons {
    private val logger = this.getLoggerEx()
    private val iconsByComponent = mutableMapOf<String, ComponentIcon>()
    private val imagesByLibrary =
        mutableMapOf<String, CompletableFuture<Map<String, BufferedImage>>>()

    private val imageListeners = CopyOnWriteArrayList<Runnable>()

    fun addImageListener(listener: Runnable) {
        imageListeners += listener
    }

    fun removeImageListener(listener: Runnable) {
        imageListeners -= listener
    }

    fun notifyImageLoaded() {
        imageListeners.forEach { it.run() }
    }

    fun get(componentId: String): ComponentIcon {
        return iconsByComponent.getOrPut(componentId) { ComponentIcon() }
    }

    fun loadImage(iconName: String): CompletableFuture<BufferedImage?> {
        val parts = iconName.split('/', limit = 2)
        if (parts.size != 2) {
            return CompletableFuture.completedFuture(null)
        }

        val (library, name) = parts
        return loadLibrary(library).thenApply { images -> images[name] }
    }

    private fun loadLibrary(library: String): CompletableFuture<Map<String, BufferedImage>> {
        return imagesByLibrary.getOrPut(library) {
            loadLibraryImages(library).exceptionally { failure ->
                logger.debug("Failed to load icon library '$library'.", failure)
                emptyMap()
            }
        }
    }

    private fun loadLibraryImages(library: String): CompletableFuture<Map<String, BufferedImage>> {
        return try {
            IconPickerSprites.loadImages(library)
        } catch (e: Throwable) {
            CompletableFuture.failedFuture(e)
        }
    }
}
