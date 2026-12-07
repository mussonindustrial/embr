package com.mussonindustrial.ignition.embr.periscope.component

import com.inductiveautomation.ignition.client.icons.InteractiveIcon
import com.inductiveautomation.ignition.client.icons.VectorIcons
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.Html
import com.mussonindustrial.ignition.embr.periscope.ui.PeriscopeColors
import java.awt.Color
import java.awt.Component
import javax.swing.Icon
import javax.swing.JTree
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeCellRenderer

class PaletteCellRenderer : DefaultTreeCellRenderer() {

    override fun getTreeCellRendererComponent(
        tree: JTree,
        value: Any?,
        selected: Boolean,
        expanded: Boolean,
        leaf: Boolean,
        row: Int,
        hasFocus: Boolean,
    ): Component {
        val item = (value as? DefaultMutableTreeNode)?.userObject
        val label = (item as? PaletteFolder)?.name.orEmpty()
        super.getTreeCellRendererComponent(tree, label, selected, expanded, leaf, row, hasFocus)

        when (item) {
            is PaletteHint -> renderHint(item, selected)
            is PaletteSection -> renderSection(item)
            is PaletteVariant -> renderVariant(item, selected)
            is ComponentInfo -> renderComponent(item, selected)
        }
        return this
    }

    private fun renderHint(item: PaletteHint, selected: Boolean) {
        text = item.text
        icon = null
        toolTipText = null
        if (!selected) {
            foreground = Color.GRAY
        }
    }

    private fun renderSection(item: PaletteSection) {
        text = item.name
        icon = VectorIcons.get(item.iconName)
        toolTipText = null
    }

    private fun renderVariant(item: PaletteVariant, selected: Boolean) {
        text = item.variant.name
        icon = findIcon(item.info, selected)
        toolTipText =
            createTooltip(
                listOfNotNull("${item.info.name} - ${item.variant.name}", item.variant.description),
            )
    }

    private fun renderComponent(info: ComponentInfo, selected: Boolean) {
        val diagnostics = info.diagnostics
        text = if (diagnostics.isEmpty()) info.name else "${info.name}  (!)"
        icon = findIcon(info, selected)

        toolTipText =
            createTooltip(
                listOfNotNull(info.definition.description, info.id, info.path) + diagnostics,
            )

        if (diagnostics.isNotEmpty() && !selected) {
            foreground = PeriscopeColors.ORANGE
        }
    }

    private fun findIcon(info: ComponentInfo, selected: Boolean): Icon {
        if (!selected) {
            return info.icon
        }
        return (info.icon as? InteractiveIcon)?.selected ?: info.icon
    }

    private fun createTooltip(lines: List<String>): String {
        return lines.joinToString("<br>", "<html>", "</html>") { Html.escape(it) }
    }
}
