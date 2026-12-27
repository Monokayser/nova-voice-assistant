package app.nova.assistant.speech

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/** The bundled offline English speech model: unpacked once, then shared by everything that listens. */
class SpeechModel(private val context: Context) {
    private val lock = Mutex()
    private var model: Model? = null

    suspend fun get(): Model = lock.withLock {
        model ?: withContext(Dispatchers.IO) {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            Model(unpacked().path)
        }.also { model = it }
    }

    private fun unpacked(): File {
        val home = File(context.noBackupFilesDir, "speech-model")
        val done = File(home, "ready-$VERSION")
        if (done.exists()) return home
        home.deleteRecursively()
        home.mkdirs()
        val root = home.canonicalPath + File.separator
        ZipInputStream(context.assets.open("model-en.zip")).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val target = File(home, entry.name)
                if (!target.canonicalPath.startsWith(root)) throw IOException("Unexpected path in speech model")
                target.parentFile?.mkdirs()
                target.outputStream().use(zip::copyTo)
            }
        }
        // Written last, so an interrupted unpack starts again next time.
        done.createNewFile()
        return home
    }

    private companion object {
        const val VERSION = "small-en-us-0.15"
    }
}
