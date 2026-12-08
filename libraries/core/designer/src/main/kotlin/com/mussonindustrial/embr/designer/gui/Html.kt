package com.mussonindustrial.embr.designer.gui

import java.awt.Color

object Html {
    fun escape(text: String): String {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    }

    fun hex(color: Color): String {
        return "#%02x%02x%02x".format(color.red, color.green, color.blue)
    }
}
