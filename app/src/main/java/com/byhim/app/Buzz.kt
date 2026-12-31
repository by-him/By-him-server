@file:Suppress("DEPRECATION")
package com.byhim.app

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator

/** اهتزاز التحديث: نقرة قصيرة عند الضغط، ونبضتين لما يخلص. */
object Buzz {
    private fun play(context: Context, effect: VibrationEffect) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (vibrator.hasVibrator()) runCatching { vibrator.vibrate(effect) }
    }
    fun tap(context: Context) = play(context, VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    fun light(context: Context) = play(context, VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
    fun done(context: Context) = play(context, VibrationEffect.createWaveform(longArrayOf(0, 90, 110, 160), -1))
}
