package bd.dev.pht.mylock.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Stores the master PIN as a salted PBKDF2-HMAC-SHA256 digest encrypted with an
 * Android Keystore AES-256-GCM key, alongside locked package preferences and theme mode.
 */
class SecurityPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(readThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _relockMode = MutableStateFlow(readRelockMode())
    val relockMode: StateFlow<RelockMode> = _relockMode.asStateFlow()

    private val _lockSelf = MutableStateFlow(prefs.getBoolean(KEY_LOCK_SELF, true))
    val lockSelf: StateFlow<Boolean> = _lockSelf.asStateFlow()

    private val _lockedPackages = MutableStateFlow(readLockedPackages())
    val lockedPackages: StateFlow<Set<String>> = _lockedPackages.asStateFlow()

    private val _isPinSet = MutableStateFlow(hasPin())
    val isPinSet: StateFlow<Boolean> = _isPinSet.asStateFlow()

    fun hasPin(): Boolean {
        return !prefs.getString(KEY_ENCRYPTED_PIN, null).isNullOrEmpty() &&
            !prefs.getString(KEY_PIN_IV, null).isNullOrEmpty() &&
            !prefs.getString(KEY_PIN_SALT, null).isNullOrEmpty()
    }

    fun savePin(pin: String): Boolean {
        if (!isValidPinFormat(pin)) return false
        return try {
            val salt = ByteArray(SALT_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
            val hash = derivePinHash(pin, salt)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val encryptedHash = cipher.doFinal(hash)
            val iv = cipher.iv

            prefs.edit()
                .putString(KEY_ENCRYPTED_PIN, Base64.encodeToString(encryptedHash, Base64.NO_WRAP))
                .putString(KEY_PIN_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .apply()

            _isPinSet.value = true
            true
        } catch (e: Exception) {
            false
        }
    }

    fun verifyPin(pin: String): Boolean {
        if (!isValidPinFormat(pin)) return false
        val encBase64 = prefs.getString(KEY_ENCRYPTED_PIN, null) ?: return false
        val ivBase64 = prefs.getString(KEY_PIN_IV, null) ?: return false
        val saltBase64 = prefs.getString(KEY_PIN_SALT, null) ?: return false

        return try {
            val encryptedHash = Base64.decode(encBase64, Base64.NO_WRAP)
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val salt = Base64.decode(saltBase64, Base64.NO_WRAP)

            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val storedHash = cipher.doFinal(encryptedHash)
            val candidateHash = derivePinHash(pin, salt)

            MessageDigest.isEqual(storedHash, candidateHash)
        } catch (e: Exception) {
            false
        }
    }

    fun getLockedPackagesSnapshot(): Set<String> {
        return prefs.getStringSet(KEY_LOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()
    }

    fun isPackageLocked(packageName: String): Boolean {
        return getLockedPackagesSnapshot().contains(packageName)
    }

    fun setPackageLocked(packageName: String, locked: Boolean) {
        val current = getLockedPackagesSnapshot().toMutableSet()
        if (locked) current.add(packageName) else current.remove(packageName)
        prefs.edit().putStringSet(KEY_LOCKED_PACKAGES, current).apply()
        _lockedPackages.value = current.toSet()
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setRelockMode(mode: RelockMode) {
        prefs.edit().putString(KEY_RELOCK_MODE, mode.name).apply()
        _relockMode.value = mode
    }

    fun setLockSelf(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_SELF, enabled).apply()
        _lockSelf.value = enabled
    }

    fun setProtectionNeedsCheck(needed: Boolean) {
        prefs.edit().putBoolean(KEY_PROTECTION_NEEDS_CHECK, needed).apply()
    }

    fun isProtectionCheckNeeded(): Boolean {
        return prefs.getBoolean(KEY_PROTECTION_NEEDS_CHECK, false)
    }

    fun getRelockModeSnapshot(): RelockMode = readRelockMode()

    private fun readLockedPackages(): Set<String> {
        return prefs.getStringSet(KEY_LOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()
    }

    private fun readThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    private fun readRelockMode(): RelockMode {
        val raw = prefs.getString(KEY_RELOCK_MODE, RelockMode.IMMEDIATE.name)
        return runCatching { RelockMode.valueOf(raw ?: RelockMode.IMMEDIATE.name) }
            .getOrDefault(RelockMode.IMMEDIATE)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun derivePinHash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        return factory.generateSecret(spec).encoded
    }

    companion object {
        private const val PREFS_NAME = "mylock_secure_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "bd_dev_pht_mylock_master_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val PBKDF2_ITERATIONS = 12000
        private const val HASH_BITS = 256
        private const val GCM_TAG_BITS = 128
        private const val SALT_LENGTH_BYTES = 16

        private const val KEY_ENCRYPTED_PIN = "encrypted_pin_hash"
        private const val KEY_PIN_IV = "encrypted_pin_iv"
        private const val KEY_PIN_SALT = "encrypted_pin_salt"
        private const val KEY_LOCKED_PACKAGES = "locked_packages"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_RELOCK_MODE = "relock_mode"
        private const val KEY_LOCK_SELF = "lock_self_on_open"
        private const val KEY_PROTECTION_NEEDS_CHECK = "protection_needs_check"

        const val PIN_LENGTH = 4

        fun isValidPinFormat(pin: String): Boolean {
            return pin.length == PIN_LENGTH && pin.all { it.isDigit() }
        }
    }
}
