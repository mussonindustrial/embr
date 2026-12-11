package com.mussonindustrial.embr.snmp.opc

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite

abstract class StaticAddressSpace(deviceContext: DeviceContext, composite: AddressSpaceComposite) :
    DeviceContextManagedAddressSpaceFragment(deviceContext, composite) {

    init {
        lifecycleManager.addStartupTask { addNodes() }
        lifecycleManager.addShutdownTask {
            nodeManager.nodes.forEach { nodeManager.removeNode(it) }
        }
    }

    protected abstract fun addNodes()
}
