package app.nova.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import app.nova.assistant.data.Settings
import app.nova.assistant.data.Store
import app.nova.assistant.speech.Speaker
import app.nova.assistant.speech.SpeechModel

class NovaApp : Application() {
    val settings by lazy { Settings(this) }
    val store by lazy { Store(this) }
    val model by lazy { SpeechModel(this) }
    val speaker by lazy { Speaker(this) }
    val sounds by lazy { Sounds(this) { settings.now.sounds } }
    val assistant by lazy { Assistant(this) }

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_LISTENING, getString(R.string.channel_listening), NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_WAKE, getString(R.string.channel_wake), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    companion object {
        const val CHANNEL_REMINDERS = "reminders"
        const val CHANNEL_LISTENING = "listening"
        const val CHANNEL_WAKE = "wake"
    }
}

val Context.nova: NovaApp get() = applicationContext as NovaApp
