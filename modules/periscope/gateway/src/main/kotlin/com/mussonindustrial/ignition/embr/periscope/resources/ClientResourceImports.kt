package com.mussonindustrial.ignition.embr.periscope.resources

import com.mussonindustrial.ignition.embr.periscope.js.ClientResourceImportRewriter
import com.mussonindustrial.ignition.embr.periscope.js.ClientResourceImportRewriter.Companion.SYSTEM_PREFIX
import com.mussonindustrial.ignition.embr.periscope.js.JavaScriptImportScanner

class ClientResourceImports(val resources: List<String>, val modules: List<String>) {

    companion object {
        private val PACKAGE_NAME = Regex("""^[A-Za-z@][\w@/.-]*$""")

        fun find(path: String, source: String): ClientResourceImports {
            val resources = linkedSetOf<String>()
            val modules = linkedSetOf<String>()

            JavaScriptImportScanner(source).scan().forEach { found ->
                val resourcePath =
                    ClientResourceImportRewriter.findResourcePath(path, found.specifier)

                when {
                    resourcePath != null -> resources += resourcePath
                    isModule(found.specifier) -> modules += found.specifier
                }
            }

            return ClientResourceImports(resources.toList(), modules.toList())
        }

        private fun isModule(specifier: String): Boolean {
            return specifier.startsWith(SYSTEM_PREFIX) || PACKAGE_NAME.matches(specifier)
        }
    }
}
