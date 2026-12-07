package com.mussonindustrial.ignition.embr.periscope.js

import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.teamdev.jxbrowser.browser.Browser
import com.teamdev.jxbrowser.engine.Engine
import com.teamdev.jxbrowser.js.JsFunctionCallback
import com.teamdev.jxbrowser.js.JsObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.jvm.optionals.getOrNull

class PeriscopeDesignerBridge(private val engine: Engine) : DesignerWebBridge {

    companion object {
        private const val SCRIPT_PATH = "/static/embr-periscope-designer-web.js"
        private const val REPLY_TIMEOUT_SECONDS = 15L
        private const val CLOSE_WAIT_MS = 5000L
    }

    private class Page(
        val browser: Browser,
        val module: JsObject,
        val renderProcess: ProcessHandle?,
    )

    private val logger = this.getLoggerEx()

    private val bridgeThread = Executors.newSingleThreadExecutor {
        Thread(it, "embr-periscope-bridge").apply { isDaemon = true }
    }
    private val pendingReplies = PendingReplies()
    private val sharedReplyCallback = JsFunctionCallback { arguments ->
        BridgeReply.fromArguments(arguments)?.let(pendingReplies::complete)
        null
    }
    private val reloadListeners = CopyOnWriteArrayList<() -> Unit>()
    private var page: Page? = null

    init {
        bridgeThread.execute {
            try {
                findPage()
            } catch (e: Exception) {
                logger.warn("Failed to load the Periscope web view.", e)
            }
        }
    }

    fun addReloadListener(listener: () -> Unit) {
        reloadListeners += listener
    }

    private fun findPage(): Page {
        return page ?: loadPage().also { page = it }
    }

    private fun loadPage(): Page {
        val script =
            requireNotNull(javaClass.getResource(SCRIPT_PATH)) {
                "Could not find $SCRIPT_PATH on classpath"
            }
        val browser = engine.newBrowser()
        browser.navigation().loadUrlAndWait("about:blank")
        val frame = browser.mainFrame().get()
        frame.executeJavaScript<Void>(script.readText())
        val module =
            frame.executeJavaScript<JsObject>(BridgeProtocol.MODULE)
                ?: error("JavaScript bridge module not found.")
        module.call<Any>(BridgeProtocol.CONNECT, sharedReplyCallback)
        val renderProcess = ProcessHandle.of(frame.renderProcess().pid().toLong()).getOrNull()
        return Page(browser, module, renderProcess)
    }

    override fun <T> invoke(
        service: String,
        method: String,
        payload: String,
        parse: (String) -> T,
    ): CompletableFuture<T> {
        val result = CompletableFuture<T>()
        val call = Runnable {
            val isCancelledWhileQueued = result.isDone
            if (isCancelledWhileQueued) {
                return@Runnable
            }

            try {
                result.complete(parse(dispatchAndAwaitReply(service, method, payload)))
            } catch (e: Exception) {
                logger.debug("Bridge call '$service.$method' failed.", e)
                result.completeExceptionally(e)
            }
        }
        try {
            bridgeThread.execute(call)
        } catch (e: RejectedExecutionException) {
            result.completeExceptionally(e)
        }
        return result
    }

    private fun dispatchAndAwaitReply(service: String, method: String, payload: String): String {
        val pending = pendingReplies.open()
        try {
            findPage()
                .module
                .call<Any>(BridgeProtocol.DISPATCH, pending.id, service, method, payload)
            return pending.value.get(REPLY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            logger.warn("The Periscope web view did not answer '$service.$method'. Reloading it.")
            reloadPage()
            throw e
        } finally {
            pendingReplies.close(pending)
        }
    }

    private fun reloadPage() {
        page?.let(::closeInBackground)
        page = null
        reloadListeners.forEach { it() }
    }

    private fun closeInBackground(page: Page) {
        val closing = Thread({ close(page) }, "embr-periscope-bridge-close")
        closing.isDaemon = true
        closing.start()
    }

    private fun close(page: Page) {
        val closingBrowser =
            Thread({ runCatching { page.browser.close() } }, "embr-periscope-browser-close")
        closingBrowser.isDaemon = true
        closingBrowser.start()
        closingBrowser.join(CLOSE_WAIT_MS)

        val isStillRunningScript = closingBrowser.isAlive
        if (isStillRunningScript) {
            page.renderProcess?.destroyForcibly()
        }
    }

    fun close() {
        bridgeThread.execute { page?.browser?.close() }
        bridgeThread.shutdown()
    }
}
