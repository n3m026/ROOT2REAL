package io.github.luffy016.roottoreal

import android.app.Application
import androidx.room.Room
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.RtrDb

class RtrApp : Application() {
    // One database per process: the app, alarm receivers and the widget share it.
    // Never add a destructive fallback (REL-03): migrations are additive (see RtrDb).
    val repo by lazy { Repo(Room.databaseBuilder(this, RtrDb::class.java, "rtr.db").build()) }

    override fun onCreate() {
        super.onCreate()
        Env.install(AndroidPlatform(this))
        Reminders.channels(this)
    }
}
