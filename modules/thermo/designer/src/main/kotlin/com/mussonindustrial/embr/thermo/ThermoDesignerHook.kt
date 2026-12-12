package com.mussonindustrial.embr.thermo

import com.inductiveautomation.ignition.common.expressions.ExpressionFunctionManager
import com.inductiveautomation.ignition.common.licensing.LicenseState
import com.inductiveautomation.ignition.common.script.ScriptManager
import com.inductiveautomation.ignition.designer.model.AbstractDesignerModuleHook
import com.inductiveautomation.ignition.designer.model.DesignerContext
import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.expressions.addFunction
import com.mussonindustrial.embr.common.logging.getLogger
import com.mussonindustrial.embr.common.scripting.addScriptModule
import com.mussonindustrial.embr.thermo.expressions.IF97ExpressionFunction
import com.mussonindustrial.embr.thermo.expressions.ThermoExpressionFunctions
import com.mussonindustrial.embr.thermo.scripting.IF97ScriptModuleImpl
import com.mussonindustrial.embr.thermo.scripting.ThermoScriptModules

@Suppress("unused")
class ThermoDesignerHook : AbstractDesignerModuleHook() {
    private val logger = this.getLogger()
    private lateinit var context: ThermoDesignerContext

    override fun startup(context: DesignerContext, activationState: LicenseState) {
        logger.debug("Embr-Thermodynamics module startup.")
        this.context = ThermoDesignerContext(context)
    }

    override fun shutdown() {
        logger.debug("Embr-Thermodynamics module shutdown.")
    }

    override fun initializeScriptManager(manager: ScriptManager) {
        manager.addScriptModule(
            ThermoScriptModules.if97,
            IF97ScriptModuleImpl(),
            IgnitionScope.DESIGNER,
        )
    }

    override fun configureFunctionFactory(factory: ExpressionFunctionManager) {
        factory.addFunction(
            ThermoExpressionFunctions.if97,
            IF97ExpressionFunction(),
            IgnitionScope.DESIGNER,
        )
        super.configureFunctionFactory(factory)
    }
}
