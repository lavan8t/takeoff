package dev.takeoff.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dev.takeoff.ui.theme.AccentPreset
import dev.takeoff.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class TakeoffPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _apiKey = MutableStateFlow(loadApiKey())
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _themeMode = MutableStateFlow(loadEnum(KEY_THEME_MODE, ThemeMode.SYSTEM))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accentPreset = MutableStateFlow(loadEnum(KEY_ACCENT_PRESET, AccentPreset.DYNAMIC))
    val accentPreset: StateFlow<AccentPreset> = _accentPreset.asStateFlow()

    private val _usePureBlack = MutableStateFlow(prefs.getBoolean(KEY_PURE_BLACK, false))
    val usePureBlack: StateFlow<Boolean> = _usePureBlack.asStateFlow()

    private val _preferredLiveModel = MutableStateFlow(prefs.getString(KEY_LIVE_MODEL, "").orEmpty())
    val preferredLiveModel: StateFlow<String> = _preferredLiveModel.asStateFlow()

    private val _preferredDecisionsModel = MutableStateFlow(prefs.getString(KEY_DECISIONS_MODEL, "").orEmpty())
    val preferredDecisionsModel: StateFlow<String> = _preferredDecisionsModel.asStateFlow()

    private val _screenStreamEnabled = MutableStateFlow(prefs.getBoolean(KEY_SCREEN_STREAM, true))
    val screenStreamEnabled: StateFlow<Boolean> = _screenStreamEnabled.asStateFlow()

    private val _pixelDiffGateEnabled = MutableStateFlow(prefs.getBoolean(KEY_PIXEL_DIFF_GATE, true))
    val pixelDiffGateEnabled: StateFlow<Boolean> = _pixelDiffGateEnabled.asStateFlow()

    fun currentApiKey(): String = _apiKey.value

    fun setApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        _apiKey.value = cleaned
        if (cleaned.isEmpty()) {
            prefs.edit()
                .remove(KEY_API_KEY_ENC)
                .remove(KEY_API_KEY_IV)
                .remove(KEY_API_KEY_PLAIN)
                .commit()
            return
        }

        val encrypted = runCatching { encryptWithKeystore(cleaned) }.getOrNull()
        val editor = prefs.edit()
        if (encrypted != null) {
            editor
                .putString(KEY_API_KEY_ENC, encrypted.first)
                .putString(KEY_API_KEY_IV, encrypted.second)
                .remove(KEY_API_KEY_PLAIN)
        } else {
            editor
                .putString(KEY_API_KEY_PLAIN, cleaned)
                .remove(KEY_API_KEY_ENC)
                .remove(KEY_API_KEY_IV)
        }
        editor.commit()
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun setAccentPreset(preset: AccentPreset) {
        _accentPreset.value = preset
        prefs.edit().putString(KEY_ACCENT_PRESET, preset.name).apply()
    }

    fun setUsePureBlack(enabled: Boolean) {
        _usePureBlack.value = enabled
        prefs.edit().putBoolean(KEY_PURE_BLACK, enabled).apply()
    }

    fun setPreferredLiveModel(model: String) {
        val cleaned = model.trim()
        _preferredLiveModel.value = cleaned
        prefs.edit().putString(KEY_LIVE_MODEL, cleaned).apply()
    }

    fun setPreferredDecisionsModel(model: String) {
        val cleaned = model.trim()
        _preferredDecisionsModel.value = cleaned
        prefs.edit().putString(KEY_DECISIONS_MODEL, cleaned).apply()
    }

    fun setScreenStreamEnabled(enabled: Boolean) {
        _screenStreamEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SCREEN_STREAM, enabled).apply()
    }

    fun setPixelDiffGateEnabled(enabled: Boolean) {
        _pixelDiffGateEnabled.value = enabled
        prefs.edit().putBoolean(KEY_PIXEL_DIFF_GATE, enabled).apply()
    }

    private fun loadApiKey(): String {
        val enc = prefs.getString(KEY_API_KEY_ENC, null)
        val iv = prefs.getString(KEY_API_KEY_IV, null)
        if (!enc.isNullOrEmpty() && !iv.isNullOrEmpty()) {
            val decrypted = runCatching { decryptWithKeystore(enc, iv) }.getOrNull()
            if (!decrypted.isNullOrEmpty()) {
                return decrypted.trim()
            }
        }
        return prefs.getString(KEY_API_KEY_PLAIN, "").orEmpty().trim()
    }

    private inline fun <reified T : Enum<T>> loadEnum(key: String, fallback: T): T {
        val raw = prefs.getString(key, null) ?: return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptWithKeystore(plainText: String): Pair<String, String> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val ciphertext = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val encB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        return encB64 to ivB64
    }

    private fun decryptWithKeystore(encB64: String, ivB64: String): String {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val secretKey = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            ?: throw IllegalStateException("Keystore key missing")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
        val plain = cipher.doFinal(Base64.decode(encB64, Base64.NO_WRAP))
        return String(plain, StandardCharsets.UTF_8)
    }

    companion object {
        private const val PREFS_NAME = "takeoff_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "takeoff_gemini_api_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_API_KEY_ENC = "api_key_enc"
        private const val KEY_API_KEY_IV = "api_key_iv"
        private const val KEY_API_KEY_PLAIN = "api_key_plain"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ACCENT_PRESET = "accent_preset"
        private const val KEY_PURE_BLACK = "use_pure_black"
        private const val KEY_LIVE_MODEL = "preferred_live_model"
        private const val KEY_DECISIONS_MODEL = "preferred_decisions_model"
        private const val KEY_SCREEN_STREAM = "screen_stream_enabled"
        private const val KEY_PIXEL_DIFF_GATE = "pixel_diff_gate_enabled"
    }
}
