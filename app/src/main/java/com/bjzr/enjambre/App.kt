package com.bjzr.enjambre

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import java.io.File

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ctx = this
        Store.init(this)
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("enjambre", "Agentes", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                File(filesDir, "crash.txt").writeText(
                    "Enjambre 1.0.0\n" + error.stackTraceToString()
                )
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        lateinit var ctx: Context
        const val VERSION = "1.0.0"
    }
}
