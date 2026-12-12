package io.github.bortokox.xiaomiutilitytool

import android.app.Application
import android.content.Context
import io.github.bortokox.xiaomiutilitytool.util.AppLanguage

class App : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguage.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
