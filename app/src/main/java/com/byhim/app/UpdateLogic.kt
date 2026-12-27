package com.byhim.app

/** Version rules with no Android in them, so they can be unit tested. */
object UpdateLogic {
    fun isForced(current: Int, minVersionCode: Int) = current < minVersionCode
}
