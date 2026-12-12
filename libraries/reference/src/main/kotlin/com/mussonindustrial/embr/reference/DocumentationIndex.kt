package com.mussonindustrial.embr.reference

fun documentationIndexHtml(module: ModuleInfo, docsUrl: String): String {
    return """
        <!DOCTYPE html>
        <html lang="en">
          <head>
            <meta charset="utf-8">
            <title>${module.name} ${module.version}</title>
            <meta http-equiv="refresh" content="0; url=$docsUrl">
          </head>
          <body>
            <p><a href="$docsUrl">${module.name} ${module.version} documentation</a></p>
            <p><a href="reference.json">Module reference (JSON)</a></p>
          </body>
        </html>
        """
        .trimIndent()
}
