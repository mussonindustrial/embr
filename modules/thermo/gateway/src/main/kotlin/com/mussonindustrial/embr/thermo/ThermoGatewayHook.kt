package com.mussonindustrial.embr.thermo

import com.inductiveautomation.ignition.common.expressions.ExpressionFunctionManager
import com.inductiveautomation.ignition.common.licensing.LicenseState
import com.inductiveautomation.ignition.common.script.ScriptManager
import com.inductiveautomation.ignition.gateway.model.AbstractGatewayModuleHook
import com.inductiveautomation.ignition.gateway.model.GatewayContext
import com.mussonindustrial.embr.common.Embr
import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.expressions.addFunction
import com.mussonindustrial.embr.common.logging.getLogger
import com.mussonindustrial.embr.common.scripting.addScriptModule
import com.mussonindustrial.embr.thermo.expressions.IF97ExpressionFunction
import com.mussonindustrial.embr.thermo.expressions.ThermoExpressionFunctions
import com.mussonindustrial.embr.thermo.scripting.IF97ScriptModuleImpl
import com.mussonindustrial.embr.thermo.scripting.ThermoScriptModules
import java.util.Optional

@Suppress("unused")
class ThermoGatewayHook : AbstractGatewayModuleHook() {
    private val logger = this.getLogger()
    private lateinit var context: ThermoGatewayContext

    override fun setup(context: GatewayContext) {
        this.context = ThermoGatewayContext(context)
    }

    override fun startup(activationState: LicenseState) {
        logger.debug("Embr-Thermodynamics module startup.")
    }

    override fun shutdown() {
        logger.debug("Embr-Thermodynamics module shutdown.")
    }

    override fun initializeScriptManager(manager: ScriptManager) {
        manager.addScriptModule(
            ThermoScriptModules.if97,
            IF97ScriptModuleImpl(),
            IgnitionScope.GATEWAY,
        )
    }

    override fun configureFunctionFactory(factory: ExpressionFunctionManager) {
        factory.addFunction(
            ThermoExpressionFunctions.if97,
            IF97ExpressionFunction(),
            IgnitionScope.GATEWAY,
        )
        super.configureFunctionFactory(factory)
    }

    override fun getMountedResourceFolder(): Optional<String> {
        return Optional.of("static")
    }

    override fun getMountPathAlias(): Optional<String> {
        return Optional.of(Meta.shortId)
    }

    override fun isFreeModule(): Boolean {
        return !Embr.isLicenseRequired()
    }

    override fun isMakerEditionCompatible(): Boolean {
        return true
    }
}
