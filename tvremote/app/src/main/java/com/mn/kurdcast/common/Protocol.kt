package com.mn.kurdcast.common

/** What the phone and the TV box say to each other over HTTP on the local network. */
object Protocol {
    const val PORT = 8765
    const val FILE_PORT = 8766
    const val NSD_TYPE = "_kurdcast._tcp."
    const val HEADER_TOKEN = "X-Token"
    const val VERSION = 1

    // screens on the TV
    const val SCREEN_HOME = "home"
    const val SCREEN_PLAYER = "player"
    const val SCREEN_BROWSER = "browser"
    const val SCREEN_OTHER = "other"

    // open modes
    const val MODE_AUTO = "auto"
    const val MODE_PLAYER = "player"
    const val MODE_BROWSER = "browser"

    const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
}
