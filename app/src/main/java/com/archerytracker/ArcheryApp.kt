package com.archerytracker

import android.app.Application
import com.archerytracker.data.ArcheryDao
import com.archerytracker.data.ArcheryDatabase

class ArcheryApp : Application() {
    val dao: ArcheryDao by lazy { ArcheryDatabase.create(this).dao() }
}
