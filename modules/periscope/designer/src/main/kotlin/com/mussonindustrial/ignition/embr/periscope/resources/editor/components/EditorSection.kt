package com.mussonindustrial.ignition.embr.periscope.resources.editor.components

import com.inductiveautomation.ignition.client.IgnitionLookAndFeel
import com.inductiveautomation.ignition.client.icons.VectorIcons
import com.jidesoft.pane.CollapsiblePane
import com.mussonindustrial.ignition.embr.periscope.PeriscopeDesignerContext
import java.awt.Dimension
import javax.swing.BorderFactory
import javax.swing.JComponent

class EditorSection(
    title: String,
    content: JComponent,
    private val key: String,
    keepExpanded: Boolean = false,
) : CollapsiblePane(title) {

    private val preferences = PeriscopeDesignerContext.instance.preferences.node("editor-sections")

    init {
        collapsedIcon = VectorIcons.get("carat-right")
        expandedIcon = VectorIcons.get("carat-down")
        style = TREE_STYLE
        border = BorderFactory.createLineBorder(IgnitionLookAndFeel.Colors.Base500)
        isFocusPainted = false
        steps = 0
        contentPane = content
        isContentAreaFilled = true
        isContentBorderVisible = false

        collapse(preferences.getBoolean(key, false) && !keepExpanded)
        addPropertyChangeListener("collapsed") {
            preferences.putBoolean(key, isCollapsed)
        }
    }

    override fun getMinimumSize(): Dimension {
        val collapsedMinimum = super.getMinimumSize()
        val fullHeightMinimum = Dimension(collapsedMinimum.width, preferredSize.height)
        return if (isCollapsed) collapsedMinimum else fullHeightMinimum
    }
}
