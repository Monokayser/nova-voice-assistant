package app.nova.assistant.data

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keeps the Claude key encrypted with a key that never leaves the phone's secure hardware. */
class KeyVault(private val prefs: SharedPreferences) {
    fun has() = prefs.contains(SLOT)

    fun write(value: String?): Boolean {
        if (value == null) {
            prefs.edit().remove(SLOT).apply()
            return true
        }
        return runCatching {
            val cipher = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, key()) }
            val sealed = cipher.iv + cipher.doFinal(value.toByteArray())
            prefs.edit().putString(SLOT, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
        }.isSuccess
    }

    fun read(): String? = prefs.getString(SLOT, null)?.let { stored ->
        runCatching {
            val sealed = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(MODE)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV))
            String(cipher.doFinal(sealed, IV, sealed.size - IV))
        }.getOrNull()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val SLOT = "claudeKey"
        const val ALIAS = "nova-claude"
        const val PROVIDER = "AndroidKeyStore"
        const val MODE = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
