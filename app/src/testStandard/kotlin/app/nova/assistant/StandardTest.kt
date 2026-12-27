package app.nova.assistant

import android.content.pm.PackageManager
import app.nova.assistant.actions.Executor
import app.nova.assistant.service.isFull
import app.nova.core.Command
import app.nova.core.ScreenAction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The version for installing from a file: it must not ask for what Android blocks, and must say so honestly. */
@RunWith(RobolectricTestRunner::class)
class StandardTest {
    private val app get() = PretendPhone.app

    @Test
    fun declaresNothingThatStopsItFromInstalling() {
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SERVICES or PackageManager.GET_PERMISSIONS)
        val guards = info.services!!.mapNotNull { it.permission }
        assertFalse(guards.toString(), guards.any { "ACCESSIBILITY" in it || "NOTIFICATION_LISTENER" in it })
        assertFalse(info.requestedPermissions!!.any { it.endsWith("READ_SMS") || it.endsWith("RECEIVE_SMS") })
        assertFalse(app.isFull)
    }

    @Test
    fun saysWhatItCannotDo() {
        for (command in listOf(Command.Screen(ScreenAction.SCROLL_DOWN), Command.Tap("Send"), Command.ReadNotifications)) {
            val reply = runBlocking { Executor(app).run(command) }
            assertTrue(command.toString(), reply.failed)
            assertEquals("That needs the full version of Nova, installed from a computer.", reply.text)
        }
    }
}
