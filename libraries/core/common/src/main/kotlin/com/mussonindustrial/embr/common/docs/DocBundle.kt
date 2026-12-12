package com.mussonindustrial.embr.common.docs

import com.inductiveautomation.ignition.common.BundleUtil
import kotlin.reflect.KClass

data class DocBundle(val name: String, val path: String) {
    fun register(owner: KClass<*>) {
        BundleUtil.get().addBundle(name, owner.java.classLoader, path)
    }
}
