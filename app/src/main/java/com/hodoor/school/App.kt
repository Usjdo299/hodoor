package com.hodoor.school

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.multidex.MultiDex
import com.hodoor.school.data.AppDatabase
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

class App : Application() {

    // Load secondary dex files explicitly before anything else: the app ships
    // 3 dex files and some ROMs fail to resolve classes outside classes.dex.
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        MultiDex.install(this)
    }
    val db: AppDatabase by lazy { AppDatabase.get(this) }

    private fun isCrashProcess(): Boolean {
        return try {
            val manager = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
            manager.runningAppProcesses?.any { it.pid == android.os.Process.myPid() && it.processName.endsWith(":crash") } == true
        } catch (_: Exception) { false }
    }

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                if (isCrashProcess()) {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    exitProcess(10)
                }
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val trace = sw.toString()
                getSharedPreferences("crash", MODE_PRIVATE).edit().putString("last", trace).commit()
                val i = Intent(this, CrashActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra("trace", trace)
                }
                startActivity(i)
            } catch (_: Exception) {
            } finally {
                android.os.Process.killProcess(android.os.Process.myPid())
                exitProcess(10)
            }
        }
    }
}
