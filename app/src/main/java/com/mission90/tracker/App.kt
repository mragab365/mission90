package com.mission90.tracker

import android.app.Application
import com.mission90.tracker.water.Water

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Every time Android (re)starts the app process. Many of these in the log = vivo keeps killing it.
        if (Water.enabled(this)) Water.log(this, "App process started")
    }
}
