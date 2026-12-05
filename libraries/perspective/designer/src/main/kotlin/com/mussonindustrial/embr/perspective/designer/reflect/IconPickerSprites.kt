package com.mussonindustrial.embr.perspective.designer.reflect

import com.mussonindustrial.embr.common.reflect.getPrivateMethod
import com.mussonindustrial.embr.common.reflect.getPrivateProperty
import java.awt.image.BufferedImage
import java.util.concurrent.CompletableFuture

object IconPickerSprites {
    private const val ICON_PICKER =
        "com.inductiveautomation.perspective.designer.workspace.propertyeditor.IconPicker"

    fun loadImages(library: String): CompletableFuture<Map<String, BufferedImage>> {
        return loadSprites(library).thenApply { sprites ->
            sprites.mapValues { readImage(it.value) }
        }
    }

    private fun loadSprites(library: String): CompletableFuture<Map<String, Any>> {
        val getSprites =
            Class.forName(ICON_PICKER).getPrivateMethod("getSprites", String::class.java)
        @Suppress("UNCHECKED_CAST")
        return getSprites.invoke(null, library) as CompletableFuture<Map<String, Any>>
    }

    private fun readImage(sprite: Any): BufferedImage {
        return sprite.getPrivateProperty("image") as BufferedImage
    }
}
