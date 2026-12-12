package com.shaketheroomband.app

import android.app.Application

class StrApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Alerts.createChannels(this)
        Alerts.schedulePeriodicRefresh(this)
        Alerts.updateTopic(this)
    }
}
