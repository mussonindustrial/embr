package com.mussonindustrial.embr.snmp.agents.scripting

import com.inductiveautomation.ignition.common.script.ScriptManager
import com.mussonindustrial.embr.common.scripting.asPyScriptExecutor
import com.mussonindustrial.embr.snmp.agents.rpc.SnmpAgentRpc
import com.mussonindustrial.embr.snmp.scripting.SnmpClientScriptMethodExecutor

class SnmpAgentClientScriptModule(rpc: SnmpAgentRpc, scriptManager: ScriptManager) :
    SnmpAgentScriptModule(
        rpc,
        RpcDelegateMethods(rpc),
        SnmpClientScriptMethodExecutor(scriptManager.asPyScriptExecutor()),
    )
