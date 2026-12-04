package com.mussonindustrial.ignition.embr.periscope.component

import com.inductiveautomation.ignition.common.gson.JsonObject
import com.inductiveautomation.perspective.designer.model.DropObject
import com.mussonindustrial.ignition.embr.periscope.resources.language.ComponentVariant
import java.awt.datatransfer.Transferable
import javax.swing.JComponent
import javax.swing.TransferHandler

class PaletteTransferHandler(
    private val tree: PaletteTree,
    private val history: PaletteHistory,
) : TransferHandler() {

    companion object {
        private const val DROP_TYPE = "embr-periscope-project-component"
    }

    override fun getSourceActions(c: JComponent): Int {
        return COPY
    }

    override fun createTransferable(c: JComponent): Transferable? {
        return when (val value = tree.selectedValue) {
            is ComponentInfo -> createDropTransferable(value, null)
            is PaletteVariant -> createDropTransferable(value.info, value.variant)
            else -> null
        }
    }

    override fun exportDone(source: JComponent, data: Transferable?, action: Int) {
        if (action == NONE) {
            return
        }
        val info = tree.selectedComponent ?: return
        history.recordUse(info.id)
    }

    private fun createDropTransferable(
        info: ComponentInfo,
        variant: ComponentVariant?,
    ): Transferable {
        val size = variant?.defaultSize ?: info.definition.defaultSize
        val payload =
            JsonObject().apply {
                addProperty("type", ProjectComponents.getType(info.id))
                val name = info.name + variant?.name.orEmpty()
                addProperty("name", name.filter(Char::isLetterOrDigit))
                add("props", variant?.props ?: info.definition.defaults)
                size?.let {
                    addProperty("width", it.width)
                    addProperty("height", it.height)
                }
            }
        return DropObject.createTransferable(DROP_TYPE, payload)
    }
}
