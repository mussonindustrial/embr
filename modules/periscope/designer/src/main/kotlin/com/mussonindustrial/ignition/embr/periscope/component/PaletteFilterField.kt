package com.mussonindustrial.ignition.embr.periscope.component

import com.inductiveautomation.ignition.common.BundleUtil
import com.jidesoft.grid.QuickFilterField
import com.mussonindustrial.ignition.embr.periscope.ui.ChangeNotifier

class PaletteFilterField : QuickFilterField() {

    val changes = ChangeNotifier(this)

    val query: String
        get() = searchingText?.trim().orEmpty()

    init {
        isWildcardEnabled = true
        hintText = BundleUtil.i18n("words.search")
    }

    fun accepts(info: ComponentInfo): Boolean {
        val currentQuery = query
        if (currentQuery.isEmpty()) {
            return true
        }
        val names = listOf(info.name, info.id) + info.attributes.paletteFolders
        return names.any { matches(it, currentQuery) }
    }

    override fun applyFilter(text: String?) {
        changes.notifyChanged()
    }
}
