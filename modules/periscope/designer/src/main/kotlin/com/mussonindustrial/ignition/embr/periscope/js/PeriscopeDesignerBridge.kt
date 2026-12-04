package com.mussonindustrial.ignition.embr.periscope.js

import com.mussonindustrial.embr.common.logging.getLoggerEx
import com.teamdev.jxbrowser.browser.Browser
import com.teamdev.jxbrowser.engine.Engine
import com.teamdev.jxbrowser.js.JsFunctionCallback
import com.teamdev.jxbrowser.js.JsObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

class PeriscopeDesignerBridge(engine: Engine) : DesignerWebBridge {

    companion object {
        private const val SCRIPT_PATH = "/static/embr-periscope-designer-web.js"
        private const val REPLY_TIMEOUT_SECONDS = 15L
    }

    private val logger = this.getLoggerEx()

    private val bridgeThread = Executors.newSingleThreadExecutor {
        Thread(it, "embr-periscope-bridge").apply { isDaemon = true }
    }
    private val pendingReplies = PendingReplies()
    private val sharedReplyCallback = JsFunctionCallback { arguments ->
        BridgeReply.fromArguments(arguments)?.let(pendingReplies::complete)
        null
    }
    private val browser = CompletableFuture.supplyAsync({ engine.newBrowser() }, bridgeThread)
    private val module = browser.thenApply(::loadModule)

    private fun loadModule(browser: Browser): JsObject {
        val script =
            requireNotNull(javaClass.getResource(SCRIPT_PATH)) {
                "Could not find $SCRIPT_PATH on classpath"
            }
        browser.navigation().loadUrlAndWait("about:blank")
        val frame = browser.mainFrame().get()
        frame.executeJavaScript<Void>(script.readText())
        val module =
            frame.executeJavaScript<JsObject>(BridgeProtocol.MODULE)
                ?: error("JavaScript bridge module not found.")
        module.call<Any>(BridgeProtocol.CONNECT, sharedReplyCallback)
        return module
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
                logger.warn("Bridge call '$service.$method' failed.", e)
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
            module.join().call<Any>(BridgeProtocol.DISPATCH, pending.id, service, method, payload)
            return pending.value.get(REPLY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } finally {
            pendingReplies.close(pending)
        }
    }

    fun close() {
        bridgeThread.execute { browser.join().close() }
        bridgeThread.shutdown()
    }
}
