package com.mussonindustrial.ignition.embr.periscope.resources.editor.language

import com.mussonindustrial.ignition.embr.periscope.resources.editor.components.ScriptEditor
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.completion.TypeScriptAutoCompletion
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.completion.TypeScriptCompletionProvider
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.editing.FormatOnType
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.editing.ImportBraceCloser
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.editing.JsxTagCloser
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.editing.LinkedTagEditor
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.hints.InlayHints
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.hints.QuickInfoToolTipSupplier
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.hints.SignatureHelpPopup
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.navigation.DefinitionLinkGenerator
import com.mussonindustrial.ignition.embr.periscope.resources.editor.language.navigation.SymbolHighlighter
import com.mussonindustrial.ignition.embr.periscope.resources.language.TypeScriptWorkspace

class LanguageFeatures(
    workspace: TypeScriptWorkspace,
    private val editor: ScriptEditor,
    path: String,
    language: ScriptLanguage,
    host: LanguageEditorHost,
    otherFiles: OtherFileEditor? = null,
) {
    private val textArea = editor.textArea
    val session = LanguageSession(workspace, path, textArea, language)
    private val navigator = LanguageNavigator(session, editor, otherFiles)

    private val autoCompletion = TypeScriptAutoCompletion(TypeScriptCompletionProvider(session))
    private val symbolHighlighter = SymbolHighlighter(session)
    private val toolTipSupplier = QuickInfoToolTipSupplier(session)
    private val linkGenerator = DefinitionLinkGenerator(session, navigator)
    private val signatureHelp = SignatureHelpPopup(session)
    private val inlayHints = InlayHints(session, textArea)
    private val jsxTagCloser = JsxTagCloser(session)
    private val importBraceCloser = ImportBraceCloser(textArea)
    private val formatOnType = FormatOnType(session)
    private val linkedTags = LinkedTagEditor(session)

    init {
        LanguageCommands(
            session,
            editor,
            navigator,
            signatureHelp = signatureHelp,
            inlayHints = inlayHints,
        )
        session.refreshOnEdit(400, onOtherResources = true) {
            session.request({ diagnostics(session.path) }) { host.showDiagnostics(it.diagnostics) }
        }
    }

    fun install() {
        session.install()
        autoCompletion.install(textArea)
        symbolHighlighter.install()
        signatureHelp.install()
        jsxTagCloser.install()
        importBraceCloser.install()
        formatOnType.install()
        linkedTags.install()
        textArea.toolTipSupplier = toolTipSupplier
        textArea.linkGenerator = linkGenerator
    }

    fun uninstall() {
        textArea.linkGenerator = null
        textArea.toolTipSupplier = null
        linkedTags.uninstall()
        formatOnType.uninstall()
        importBraceCloser.uninstall()
        jsxTagCloser.uninstall()
        signatureHelp.uninstall()
        symbolHighlighter.uninstall()
        autoCompletion.uninstall()
        session.uninstall()
    }
}
