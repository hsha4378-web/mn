package com.mn.kurdcast.tv

import android.view.KeyEvent

/** The TV remote's number and channel keys. */
object ChannelKeys {
    fun digit(code: Int): Int = when (code) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
        else -> -1
    }
    fun isChannelKey(code: Int) = code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_CHANNEL_DOWN ||
        code == KeyEvent.KEYCODE_TV || code == KeyEvent.KEYCODE_GUIDE || code == KeyEvent.KEYCODE_LAST_CHANNEL
}
