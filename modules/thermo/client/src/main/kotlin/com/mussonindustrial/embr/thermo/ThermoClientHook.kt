package com.mussonindustrial.embr.thermo

import com.inductiveautomation.ignition.client.model.ClientContext
import com.inductiveautomation.ignition.common.expressions.ExpressionFunctionManager
import com.inductiveautomation.ignition.common.licensing.LicenseState
import com.inductiveautomation.ignition.common.script.ScriptManager
import com.inductiveautomation.vision.api.client.AbstractClientModuleHook
import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.expressions.addFunction
import com.mussonindustrial.embr.common.logging.getLogger
import com.mussonindustrial.embr.common.scripting.addScriptModule
import com.mussonindustrial.embr.thermo.expressions.IF97ExpressionFunction
import com.mussonindustrial.embr.thermo.expressions.ThermoExpressionFunctions
import com.mussonindustrial.embr.thermo.scripting.IF97ScriptModuleImpl
import com.mussonindustrial.embr.thermo.scripting.ThermoScriptModules

@Suppress("unused")
class ThermoClientHook : AbstractClientModuleHook() {
    private val logger = this.getLogger()
    private lateinit var context: ThermoClientContext

    override fun startup(context: ClientContext, activationState: LicenseState) {
        logger.debug("Embr-Thermodynamics module startup.")
        this.context = ThermoClientContext(context)
    }

    override fun shutdown() {
        logger.debug("Embr-Thermodynamics module shutdown.")
    }

    override fun initializeScriptManager(manager: ScriptManager) {
        manager.addScriptModule(
            ThermoScriptModules.if97,
            IF97ScriptModuleImpl(),
            IgnitionScope.CLIENT,
        )
    }

    override fun configureFunctionFactory(factory: ExpressionFunctionManager) {
        factory.addFunction(
            ThermoExpressionFunctions.if97,
            IF97ExpressionFunction(),
            IgnitionScope.CLIENT,
        )
        super.configureFunctionFactory(factory)
    }
}
