package nl.sbase.core.net

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

interface Sealer {
    fun seal(plain: String): String
    fun open(sealed: String): String?
}

/** AES-GCM with a key that never leaves the Android Keystore. */
class KeystoreSealer(private val alias: String = "sbase.secrets") : Sealer {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    override fun open(sealed: String): String? = runCatching {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }.getOrNull()

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

/** The answer of `/api/auth/me`. */
@Serializable
data class Account(
    val id: Long,
    val username: String,
    val email: String? = null,
    val role: String = "user",
    val modules: List<String> = emptyList(),
    val isImpersonated: Boolean = false,
    val impersonatedBy: String? = null,
) {
    fun has(vararg permissions: String) = permissions.any { it in modules }
}

/** Everything needed to reach the server. The secrets are only ever stored sealed. */
@Serializable
data class Credentials(
    val server: String? = null,
    val sessionId: String? = null,
    /** The `CF_Authorization` cookie of Cloudflare Access. */
    val accessCookie: String? = null,
    /** Other cookies that Cloudflare set next to it, ready for the `Cookie` header. */
    val accessExtras: String = "",
    val serviceId: String = "",
    val serviceSecret: String = "",
    val username: String? = null,
    /** Kept only when the user asked to stay logged in with a password. */
    val password: String? = null,
    val account: Account? = null,
) {
    val hasServiceToken get() = serviceId.isNotBlank() && serviceSecret.isNotBlank()
}

/** What stands between the app and the server. */
enum class Gate { Open, Access, Login }

class Session(private val prefs: SharedPreferences, private val sealer: Sealer) {
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(read())
    private val gateState = MutableStateFlow(Gate.Open)

    val credentials: StateFlow<Credentials> = state
    val gate: StateFlow<Gate> = gateState
    val current: Credentials get() = state.value
    val account: Account? get() = state.value.account

    /** Names the user and the server that stored data belongs to. */
    val owner: String? get() = current.let { c -> c.account?.let { "${c.server}#${it.id}" } }

    fun close(gate: Gate) {
        gateState.value = gate
    }

    fun open() {
        gateState.value = Gate.Open
    }

    @Synchronized
    fun update(change: (Credentials) -> Credentials) {
        val next = change(state.value)
        if (next == state.value) return
        prefs.edit().putString(KEY, sealer.seal(json.encodeToString(Credentials.serializer(), next))).apply()
        state.value = next
    }

    private fun read(): Credentials {
        val plain = prefs.getString(KEY, null)?.let(sealer::open) ?: return Credentials()
        return runCatching { json.decodeFromString(Credentials.serializer(), plain) }.getOrDefault(Credentials())
    }

    private companion object {
        const val KEY = "credentials"
    }
}
