package com.mussonindustrial.ignition.embr.periscope.resources

fun findComponentOwners(idsByPath: Map<String, String>): Map<String, String> {
    return idsByPath.entries
        .filter { (_, id) -> ComponentAttributes.isValidId(id) }
        .sortedBy { (path) -> path }
        .groupBy({ (_, id) -> id }, { (path) -> path })
        .mapValues { (_, paths) -> paths.first() }
}
