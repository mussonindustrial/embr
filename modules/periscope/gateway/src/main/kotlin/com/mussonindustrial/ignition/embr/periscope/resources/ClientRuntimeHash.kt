package com.mussonindustrial.ignition.embr.periscope.resources

import com.inductiveautomation.ignition.gateway.model.ModuleManager
import com.mussonindustrial.embr.common.crypto.sha256Delimited
import com.mussonindustrial.embr.common.crypto.toHex
import com.mussonindustrial.embr.perspective.gateway.routes.AssetHandler
import com.mussonindustrial.ignition.embr.periscope.Meta
import com.mussonindustrial.ignition.embr.periscope.js.modules.GlobalModule
import com.mussonindustrial.ignition.embr.periscope.js.modules.SystemModule

class ClientRuntimeHash(
    private val moduleManager: ModuleManager,
    private val assetHandler: AssetHandler,
) {
    val value: String by lazy {
        (listOfNotNull(moduleVersion) + assetHandler.hashes + virtualModuleSources)
            .map { it.toByteArray() }
            .sha256Delimited()
            .toHex()
    }

    private val moduleVersion: String?
        get() = moduleManager.getModule(Meta.MODULE_ID)?.info?.version?.toString()

    private val virtualModuleSources: List<String>
        get() = (SystemModule.all + GlobalModule.all).map { it.emit() }
}
