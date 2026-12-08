package com.example.rdpclient

import android.app.Application
import com.example.rdpclient.data.DeviceRepository
import com.example.rdpclient.data.SettingsRepository

class RdpApp : Application() {

    lateinit var devices: DeviceRepository
        private set

    lateinit var settings: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        devices = DeviceRepository(this)
        settings = SettingsRepository(this)
    }

    companion object {
        lateinit var instance: RdpApp
            private set
    }
}
