package com.mussonindustrial.ignition.embr.periscope.resources.editor.language

import com.mussonindustrial.ignition.embr.periscope.resources.compiler.Diagnostic

interface LanguageEditorHost {
    fun showDiagnostics(diagnostics: List<Diagnostic>)
}
