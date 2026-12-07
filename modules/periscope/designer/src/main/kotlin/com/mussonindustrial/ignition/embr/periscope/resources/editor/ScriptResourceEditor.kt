package com.mussonindustrial.ignition.embr.periscope.resources.editor

import com.inductiveautomation.ignition.client.util.gui.HeaderLabel
import com.inductiveautomation.ignition.common.resourcecollection.ResourcePath
import com.inductiveautomation.ignition.designer.tabbedworkspace.TabbedResourceWorkspace
import com.mussonindustrial.ignition.embr.periscope.PeriscopeDesignerContext
import com.mussonindustrial.ignition.embr.periscope.resources.ClientResource
import com.mussonindustrial.ignition.embr.periscope.resources.compiler.Compiler
import com.mussonindustrial.ignition.embr.periscope.resources.compiler.Diagnostic
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.LanguageEditorHost
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.LanguageFeatures
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.OtherFileEditor
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.ScriptLanguage
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.applyEdits
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.navigation.OutlinePanel
import com.mussonindustrial.ignition.embr.periscope.resources.language.FileEdits
import com.mussonindustrial.ignition.embr.periscope.resources.language.Location
import com.mussonindustrial.ignition.embr.periscope.resources.pathString
import javax.swing.JComponent
import javax.swing.JPanel
import net.miginfocom.swing.MigLayout
import org.fife.ui.rsyntaxtextarea.SyntaxConstants

abstract class ScriptResourceEditor<T : ClientResource>(
    workspace: TabbedResourceWorkspace,
    path: ResourcePath,
) : CompiledResourceEditor<T>(workspace, path) {

    abstract val scriptLanguage: ScriptLanguage

    override val compiler: Compiler
        get() = PeriscopeDesignerContext.instance.typeScriptCompiler

    override val virtualFileType: String
        get() = ".tsx"

    override val syntaxStyle: String
        get() = SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT

    private lateinit var language: LanguageFeatures

    private inner class LanguageHost : LanguageEditorHost {
        override fun showDiagnostics(diagnostics: List<Diagnostic>) {
            showAnalysis(diagnostics)
        }
    }

    private inner class OtherFiles : OtherFileEditor {
        override fun open(location: Location) {
            val path = location.path ?: return
            openResource(path) { it.reveal(location) }
        }

        override fun applyEdits(changes: FileEdits) {
            openResource(changes.path) { it.textArea.applyEdits(changes.edits) }
        }
    }

    override fun init(resource: T) {
        uninstallLanguage()
        super.init(resource)

        language =
            LanguageFeatures(
                    PeriscopeDesignerContext.instance.typeScriptWorkspace,
                    editor,
                    resourcePath.pathString,
                    scriptLanguage,
                    LanguageHost(),
                    OtherFiles(),
                )
                .apply { install() }
        addSidePanel(OutlinePanel(language.session, editor))
    }

    override fun createBodyPanel(resource: T, editor: JComponent): JComponent {
        return JPanel(MigLayout(BODY_LAYOUT)).apply {
            add(HeaderLabel.forKey("words.script"), "gapbottom 4")
            add(editor, "push, grow")
        }
    }

    override fun onClosed() {
        uninstallLanguage()
    }

    private fun uninstallLanguage() {
        if (::language.isInitialized) {
            language.uninstall()
        }
    }
}
