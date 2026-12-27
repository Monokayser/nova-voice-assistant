package app.nova.assistant.actions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import app.nova.core.Matcher
import app.nova.core.Translit

data class InstalledApp(val label: String, val packageName: String, val open: Intent)

/** Finds installed apps by the name someone would say. */
class Apps(private val context: Context) {
    fun all(): List<InstalledApp> {
        val packages = context.packageManager
        return packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map {
                val open = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(it.activityInfo.packageName, it.activityInfo.name)
                InstalledApp(it.loadLabel(packages).toString(), it.activityInfo.packageName, open)
            }
    }

    fun find(name: String): InstalledApp? {
        val apps = all()
        Matcher.rank(name, apps, 0.78) { it.label }.firstOrNull()?.let { return it.item }
        // "browser", "gallery" and so on are kinds of app, not names; open whichever the phone uses.
        val kind = if (Translit.isBangla(name)) Translit.latin(name) else name.lowercase()
        val intent = kinds.entries.firstOrNull { kind in it.key }?.value ?: return null
        if (context.packageManager.resolveActivity(intent, 0) == null) return null
        return InstalledApp(name, "", intent)
    }

    fun has(packageName: String) = context.packageManager.getLaunchIntentForPackage(packageName) != null

    private companion object {
        fun category(name: String): Intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, name)
        val kinds = mapOf(
            setOf("browser", "internet", "web browser", "chrome") to Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")),
            setOf("email", "mail", "my email", "inbox") to category(Intent.CATEGORY_APP_EMAIL),
            setOf("messages", "sms", "text messages", "messaging") to category(Intent.CATEGORY_APP_MESSAGING),
            setOf("phone", "dialer", "dialler", "keypad") to Intent(Intent.ACTION_DIAL),
            setOf("contacts", "address book", "phone book") to category(Intent.CATEGORY_APP_CONTACTS),
            setOf("gallery", "photos", "pictures", "my photos") to category(Intent.CATEGORY_APP_GALLERY),
            setOf("calculator") to category(Intent.CATEGORY_APP_CALCULATOR),
            setOf("calendar") to category(Intent.CATEGORY_APP_CALENDAR),
            setOf("music", "music player") to category(Intent.CATEGORY_APP_MUSIC),
            setOf("maps", "map") to category(Intent.CATEGORY_APP_MAPS),
            setOf("files", "file manager", "downloads") to category("android.intent.category.APP_FILES"),
            setOf("clock", "alarms") to Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS),
            setOf("camera") to Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            setOf("play store", "app store", "store") to Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=apps")),
        )
    }
}
