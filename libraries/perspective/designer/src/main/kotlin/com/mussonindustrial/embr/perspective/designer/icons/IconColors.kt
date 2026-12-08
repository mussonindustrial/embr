package com.mussonindustrial.embr.perspective.designer.icons

import com.inductiveautomation.ignition.client.IgnitionLookAndFeel.Colors
import java.awt.Color

data class IconColors(
    val default: Color = Colors.IconDefault,
    val selected: Color = Colors.Base100,
    val disabled: Color = Colors.DisabledForeground,
)
