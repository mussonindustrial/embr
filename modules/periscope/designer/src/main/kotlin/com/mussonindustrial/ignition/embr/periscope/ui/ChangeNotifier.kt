package com.mussonindustrial.ignition.embr.periscope.ui

import java.util.concurrent.CopyOnWriteArrayList
import javax.swing.event.ChangeEvent
import javax.swing.event.ChangeListener

class ChangeNotifier(private val source: Any) {
    private val listeners = CopyOnWriteArrayList<ChangeListener>()

    fun addListener(listener: ChangeListener) {
        listeners += listener
    }

    fun notifyChanged() {
        val event = ChangeEvent(source)
        listeners.forEach { it.stateChanged(event) }
    }
}
