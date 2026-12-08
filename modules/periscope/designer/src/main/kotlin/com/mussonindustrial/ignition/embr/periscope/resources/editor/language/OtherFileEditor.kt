package com.mussonindustrial.ignition.embr.periscope.resources.editor.language

import com.mussonindustrial.ignition.embr.periscope.resources.language.FileEdits
import com.mussonindustrial.ignition.embr.periscope.resources.language.Location

interface OtherFileEditor {
    fun open(location: Location)

    fun applyEdits(changes: FileEdits)
}
