package com.remotemic

import android.app.Application

class RemoteMicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }
    companion object {
        lateinit var instance: RemoteMicApp
            private set
    }
}