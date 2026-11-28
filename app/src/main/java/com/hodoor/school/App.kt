package com.hodoor.school

import android.app.Application
import com.hodoor.school.data.AppDatabase

class App : Application() {
    val db: AppDatabase by lazy { AppDatabase.get(this) }
}
