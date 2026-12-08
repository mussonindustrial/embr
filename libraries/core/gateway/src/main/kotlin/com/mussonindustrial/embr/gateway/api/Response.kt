package com.mussonindustrial.embr.gateway.api

import com.inductiveautomation.ignition.common.gson.JsonElement
import com.inductiveautomation.ignition.common.gson.JsonObject
import jakarta.servlet.http.HttpServletResponse
import javax.servlet.http.HttpServletResponse as JavaXHttpServletResponse
import kotlin.text.Charsets.UTF_8

fun <T : HttpServletResponse> T.sendSuccess(data: JsonElement) {
    val json = JsonObject()
    json.addProperty("status", "success")
    json.add("data", data)

    apply {
        status = HttpServletResponse.SC_OK
        contentType = "application/json"
        characterEncoding = UTF_8.toString()
        writer.println(json.toString())
        writer.close()
    }
}

fun <T : JavaXHttpServletResponse> T.sendSuccess(data: JsonElement) {
    val json = JsonObject()
    json.addProperty("status", "success")
    json.add("data", data)

    apply {
        status = HttpServletResponse.SC_OK
        contentType = "application/json"
        characterEncoding = UTF_8.toString()
        writer.println(json.toString())
        writer.close()
    }
}

fun <T : HttpServletResponse> T.sendSuccess() {
    val json = JsonObject()
    json.addProperty("status", "success")

    apply {
        status = HttpServletResponse.SC_OK
        contentType = "application/json"
        characterEncoding = UTF_8.toString()
        writer.println(json.toString())
        writer.close()
    }
}

fun <T : HttpServletResponse> T.sendError(message: String) {
    val json = JsonObject()
    json.addProperty("status", "error")
    json.addProperty("message", message)

    apply {
        status = HttpServletResponse.SC_BAD_REQUEST
        contentType = "application/json"
        characterEncoding = UTF_8.toString()
        writer.println(json.toString())
        writer.close()
    }
}

fun <T : HttpServletResponse> T.cacheForever() {
    setHeader("Cache-Control", "private, max-age=31536000, immutable")
}

fun <T : HttpServletResponse> T.cacheNever() {
    setHeader("Cache-Control", "no-store")
}

fun <T : HttpServletResponse> T.cacheRevalidate() {
    setHeader("Cache-Control", "no-cache")
}

fun <T : JavaXHttpServletResponse> T.cacheForever() {
    setHeader("Cache-Control", "private, max-age=31536000, immutable")
}

fun <T : JavaXHttpServletResponse> T.cacheNever() {
    setHeader("Cache-Control", "no-store")
}

fun <T : JavaXHttpServletResponse> T.cacheRevalidate() {
    setHeader("Cache-Control", "no-cache")
}
