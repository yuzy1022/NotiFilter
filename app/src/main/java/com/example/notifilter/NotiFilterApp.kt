package com.example.notifilter

import android.app.Application
import com.example.notifilter.data.Prefs
import com.example.notifilter.data.Repo
import com.example.notifilter.service.Releaser

class NotiFilterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Prefs.init(this)
        Releaser.ensureChannel(this)
    }
}
