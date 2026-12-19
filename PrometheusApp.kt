package com.sagar.prometheus

import android.app.Application
import com.sagar.prometheus.core.AssistantCore
import com.sagar.prometheus.data.Prefs

class PrometheusApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        AssistantCore.init(this)
    }
}
