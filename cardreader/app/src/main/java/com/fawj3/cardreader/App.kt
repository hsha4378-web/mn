package com.fawj3.cardreader

import android.app.Application
import com.fawj3.cardreader.work.Jobs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Jobs.ensureChannel(this)
    }
}
