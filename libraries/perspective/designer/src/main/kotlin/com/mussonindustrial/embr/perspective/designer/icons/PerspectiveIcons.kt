package com.mussonindustrial.embr.perspective.designer.icons

import com.inductiveautomation.ignition.client.gateway_interface.GatewayConnection
import com.inductiveautomation.ignition.client.icons.InteractiveIcon
import com.inductiveautomation.ignition.client.icons.SvgIconUtil
import com.inductiveautomation.ignition.common.XMLUtil
import com.mussonindustrial.embr.common.logging.getLoggerEx
import java.awt.Color
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import javax.swing.Icon
import org.apache.batik.anim.dom.SVGDOMImplementation
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.svg.SVGDocument

class PerspectiveIcons(private val gateway: GatewayConnection) {

    companion object {
        private const val LIBRARY_PATH = "/data/perspective/icons/%s.svg"
        private const val TIMEOUT_MS = 10_000
    }

    private val logger = this.getLoggerEx()
    private val libraries = ConcurrentHashMap<String, Map<String, Element>>()
    private val icons = ConcurrentHashMap<IconRequest, Icon>()

    fun find(path: String, size: Int, colors: IconColors = IconColors()): Icon? {
        val request = IconRequest(path, size, colors)
        return icons[request] ?: load(request)?.also { icons[request] = it }
    }

    private fun load(request: IconRequest): Icon? {
        val parts = request.path.split('/', limit = 2)
        if (parts.size != 2) {
            return null
        }

        val (libraryName, iconName) = parts
        val frame = findLibrary(libraryName)?.get(iconName) ?: return null
        return try {
            LibraryIcon(
                draw(frame, request.size, request.colors.default),
                draw(frame, request.size, request.colors.selected),
                draw(frame, request.size, request.colors.disabled),
            )
        } catch (e: Exception) {
            logger.debug("Failed to draw icon '${request.path}'.", e)
            null
        }
    }

    private fun findLibrary(name: String): Map<String, Element>? {
        return libraries[name] ?: readLibrary(name)?.also { libraries[name] = it }
    }

    private fun readLibrary(name: String): Map<String, Element>? {
        return try {
            readFrames(download(name))
        } catch (e: Exception) {
            logger.debug("Failed to download icon library '$name'.", e)
            null
        }
    }

    private fun download(libraryName: String): Document {
        val connection = createUrl(libraryName).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS

        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("${connection.responseCode} ${connection.responseMessage}")
            }

            val parsers = XMLUtil.createSafeDocumentBuilderFactory()
            parsers.isNamespaceAware = true
            return connection.inputStream.use { parsers.newDocumentBuilder().parse(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun createUrl(libraryName: String): URI {
        val address = gateway.gatewayAddress
        val port = if (address.isSsl) address.httpsPort else address.httpPort
        val path = LIBRARY_PATH.format(libraryName)
        return URI(address.protocol, null, address.address, port, path, null, null)
    }

    private fun readFrames(library: Document): Map<String, Element> {
        return library.documentElement.childElements
            .filter { it.hasAttribute("viewBox") && it.iconName.isNotEmpty() }
            .distinctBy { it.iconName }
            .associateBy { it.iconName }
    }

    private fun draw(frame: Element, size: Int, fill: Color): Icon {
        val implementation = SVGDOMImplementation.getDOMImplementation()
        val namespace = SVGDOMImplementation.SVG_NAMESPACE_URI
        val document = implementation.createDocument(namespace, "svg", null) as SVGDocument

        val root = document.documentElement
        root.setAttribute("viewBox", frame.getAttribute("viewBox"))
        val color = "#%02x%02x%02x".format(fill.red, fill.green, fill.blue)
        root.setAttribute("fill", color)
        root.setAttribute("color", color)
        frame.childElements.forEach { root.appendChild(document.importNode(it, true)) }
        return SvgIconUtil.SvgIcon(document, size, size)
    }

    private val Element.iconName: String
        get() =
            getAttribute("id").ifEmpty { childElements.firstOrNull()?.getAttribute("id").orEmpty() }

    private val Element.childElements: List<Element>
        get() = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }

    private data class IconRequest(val path: String, val size: Int, val colors: IconColors)

    private class LibraryIcon(
        private val default: Icon,
        private val selected: Icon,
        private val disabled: Icon,
    ) : Icon by default, InteractiveIcon {

        override fun getSelected(): Icon {
            return selected
        }

        override fun getFocused(): Icon {
            return selected
        }

        override fun getDisabled(): Icon {
            return disabled
        }

        override fun getInherited(): Icon {
            return default
        }
    }
}
