package com.zlc.shenxing

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Engine.applyPrefs()
    }
}
