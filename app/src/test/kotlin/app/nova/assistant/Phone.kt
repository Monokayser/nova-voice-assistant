package app.nova.assistant

import android.app.Application
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.SmsManager
import java.util.concurrent.TimeUnit
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSmsManager

/** Robolectric records texts but has no service to measure them with. */
@Implements(SmsManager::class)
class PretendTexts : ShadowSmsManager() {
    @Implementation
    @Suppress("unused")
    fun divideMessage(text: String): ArrayList<String> = arrayListOf(text)
}

/** A pretend phone with a few contacts and apps. */
object PretendPhone {
    val app: NovaApp get() = RuntimeEnvironment.getApplication() as NovaApp

    class Contacts : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor =
            MatrixCursor(columns).apply {
                fun person(name: String, number: String, main: Int = 0, type: Int = Phone.TYPE_MOBILE) = addRow(arrayOf<Any>(name, number, main, type))
                person("Ammu", "+8801711000001")
                person("Rahim Uddin", "+8801711000002")
                person("Rahim Uddin", "+8802222000002", type = Phone.TYPE_HOME)
                person("Karim Ahmed", "+8801711000003")
                person("Karim Hossain", "+8801711000004")
                person("John Smith", "+15551230005")
            }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    }

    fun addContacts() {
        Robolectric.buildContentProvider(Contacts::class.java).create("com.android.contacts")
    }

    fun install(label: String, packageName: String) {
        val packages = shadowOf(app.packageManager)
        val name = ComponentName(packageName, "$packageName.Main")
        val info = packages.addActivityIfNotPresent(name)
        info.nonLocalizedLabel = label
        packages.addOrUpdateActivity(info)
        packages.addIntentFilterForActivity(name, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    fun allow(vararg permissions: String) = shadowOf(app as Application).grantPermissions(*permissions)

    /** Everything that was opened since the last look. */
    fun opened(): Intent? = shadowOf(app as Application).nextStartedActivity

    /** Lets background work and the main thread run until [done], or fails after a few seconds. */
    fun settle(what: String = "the assistant to finish", done: () -> Boolean) {
        val until = System.nanoTime() + 8_000_000_000
        while (true) {
            // One screen refresh at a time, so animations move as they would on a phone.
            shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS)
            if (done()) return
            check(System.nanoTime() < until) { "Timed out waiting for $what; state: ${app.assistant.state.value}" }
            Thread.sleep(5)
        }
    }
}
