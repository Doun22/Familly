package fr.familly.app

import android.app.Application
import fr.familly.app.notify.Notifier

class FamillyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}
