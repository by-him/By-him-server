package com.byhim.app

import android.content.res.Resources
import android.graphics.Typeface

/** Readex at a real weight. Each XML pins the variable font to one weight. */
fun Resources.readex(weight: Int): Typeface = getFont(when {
    weight <= 350 -> R.font.readex_light
    weight <= 450 -> R.font.readex_regular
    weight <= 600 -> R.font.readex_medium
    else -> R.font.readex_bold
})
