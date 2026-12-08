package com.mussonindustrial.ignition.embr.periscope.resources.editor.language

import com.mussonindustrial.ignition.embr.periscope.resources.editor.components.ScriptEditor
import com.mussonindustrial.ignition.embr.periscope.resources.language.FileEdits
import com.mussonindustrial.ignition.embr.periscope.resources.language.Location

class LanguageNavigator(
    private val session: LanguageSession,
    private val editor: ScriptEditor,
    private val otherFiles: OtherFileEditor?,
) {
    val canOpenOtherFiles: Boolean
        get() = otherFiles != null

    fun goTo(location: Location) {
        val path = location.path ?: return
        if (path == session.path) editor.reveal(location) else otherFiles?.open(location)
    }

    fun applyEdits(changes: FileEdits) {
        if (changes.path == session.path) editor.textArea.applyEdits(changes.edits)
        else otherFiles?.applyEdits(changes)
    }
}
