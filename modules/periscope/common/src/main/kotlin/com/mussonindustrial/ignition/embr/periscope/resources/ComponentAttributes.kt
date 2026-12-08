package com.mussonindustrial.ignition.embr.periscope.resources

import com.inductiveautomation.ignition.common.gson.JsonElement
import com.inductiveautomation.ignition.common.gson.JsonObject
import com.inductiveautomation.ignition.common.gson.JsonPrimitive
import com.inductiveautomation.ignition.common.project.resource.ProjectResource
import com.inductiveautomation.ignition.common.project.resource.ProjectResourceBuilder
import com.mussonindustrial.ignition.embr.periscope.PeriscopeGson

data class ComponentAttributes(
    val id: String = "",
    val name: String = "",
    val palettePath: String = "",
    val hidden: Boolean = false,
) {
    companion object {
        const val DATA_KEY = "component"
        val EMPTY = ComponentAttributes()
        private val VALID_ID = Regex("""^[A-Za-z0-9][A-Za-z0-9.-]*$""")

        fun fromResource(resource: ProjectResource): ComponentAttributes {
            return fromJson(resource.getAttribute(DATA_KEY).orElse(null))
        }

        fun fromJson(json: JsonElement?): ComponentAttributes {
            if (json == null || !json.isJsonObject) {
                return EMPTY
            }

            val attributes = json.asJsonObject
            return ComponentAttributes(
                id = attributes.readString("id"),
                name = attributes.readString("name"),
                palettePath = attributes.readString("palettePath"),
                hidden = attributes.readBoolean("hidden"),
            )
        }

        private fun JsonObject.readPrimitive(name: String): JsonPrimitive? {
            return get(name)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
        }

        private fun JsonObject.readString(name: String): String {
            return readPrimitive(name)?.asString.orEmpty()
        }

        private fun JsonObject.readBoolean(name: String): Boolean {
            return readPrimitive(name)?.asBoolean ?: false
        }

        fun isValidId(id: String): Boolean {
            return VALID_ID.matches(id)
        }
    }

    val hasValidId: Boolean
        get() = isValidId(id)

    val isInPalette: Boolean
        get() = !hidden && paletteFolders.isNotEmpty()

    val paletteFolders: List<String>
        get() = palettePath.split('/').map { it.trim() }.filter { it.isNotEmpty() }

    fun accept(builder: ProjectResourceBuilder) {
        builder.putAttribute(DATA_KEY, PeriscopeGson.toJsonTree(this))
    }
}
