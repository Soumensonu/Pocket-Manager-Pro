package com.example.data

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.CancellationSignal

data class UserAuthState(
    val isRegistered: Boolean = false,
    val userName: String = "",
    val mobileNumber: String = "",
    val backupEmail: String = "",
    val appLockEnabled: Boolean = false,
    val securityPin: String = "",
    val biometricEnabled: Boolean = true,
    val lastBackupSentAt: String = ""
) {
    val hasValidPin: Boolean
        get() = securityPin.length == 4 && securityPin.all { it.isDigit() }
}

class UserAuthManager private constructor(private val appContext: Context) {
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getAuthState(): UserAuthState {
        val pin = prefs.getString(KEY_SECURITY_PIN, "").orEmpty()
        val lockEnabled = prefs.getBoolean(KEY_APP_LOCK_ENABLED, false) && pin.length == 4
        return UserAuthState(
            isRegistered = prefs.getBoolean(KEY_IS_REGISTERED, false),
            userName = prefs.getString(KEY_USER_NAME, "").orEmpty(),
            mobileNumber = prefs.getString(KEY_MOBILE_NUMBER, "").orEmpty(),
            backupEmail = prefs.getString(KEY_BACKUP_EMAIL, "").orEmpty(),
            appLockEnabled = lockEnabled,
            securityPin = pin,
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true),
            lastBackupSentAt = prefs.getString(KEY_LAST_BACKUP_SENT_AT, "").orEmpty()
        )
    }

    @Synchronized
    fun updateLastBackupSentAt(timestamp: String): UserAuthState {
        prefs.edit()
            .putString(KEY_LAST_BACKUP_SENT_AT, timestamp.trim())
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun saveUserIdentity(name: String, mobile: String, backupEmail: String): UserAuthState {
        prefs.edit()
            .putBoolean(KEY_IS_REGISTERED, true)
            .putString(KEY_USER_NAME, name.trim())
            .putString(KEY_MOBILE_NUMBER, mobile.trim())
            .putString(KEY_BACKUP_EMAIL, backupEmail.trim())
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun completeOnboarding(
        name: String,
        mobile: String,
        backupEmail: String,
        pin: String,
        enableAppLock: Boolean,
        enableBiometric: Boolean
    ): UserAuthState {
        val cleanPin = pin.trim()
        val hasPin = isValidPin(cleanPin)
        val lockOn = enableAppLock && hasPin
        val editor = prefs.edit()
            .putBoolean(KEY_IS_REGISTERED, true)
            .putString(KEY_USER_NAME, name.trim())
            .putString(KEY_MOBILE_NUMBER, mobile.trim())
            .putString(KEY_BACKUP_EMAIL, backupEmail.trim())
            .putBoolean(KEY_APP_LOCK_ENABLED, lockOn)
            .putBoolean(KEY_BIOMETRIC_ENABLED, enableBiometric)
        if (hasPin) {
            editor.putString(KEY_SECURITY_PIN, cleanPin)
        }
        editor.apply()
        return getAuthState()
    }

    @Synchronized
    fun skipOnboarding(): UserAuthState {
        prefs.edit()
            .putBoolean(KEY_IS_REGISTERED, true)
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun setAppPin(pin: String, enabled: Boolean, biometric: Boolean): UserAuthState {
        val cleanPin = pin.trim()
        if (!isValidPin(cleanPin)) return getAuthState()
        prefs.edit()
            .putString(KEY_SECURITY_PIN, cleanPin)
            .putBoolean(KEY_APP_LOCK_ENABLED, enabled)
            .putBoolean(KEY_BIOMETRIC_ENABLED, biometric)
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun setAppLockEnabled(enabled: Boolean): UserAuthState {
        val current = getAuthState()
        if (enabled && !current.hasValidPin) return current
        prefs.edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, enabled)
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun setBiometricEnabled(enabled: Boolean): UserAuthState {
        prefs.edit()
            .putBoolean(KEY_BIOMETRIC_ENABLED, enabled)
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun verifyPin(inputPin: String): Boolean {
        val saved = prefs.getString(KEY_SECURITY_PIN, "").orEmpty()
        return saved.length == 4 && saved == inputPin.trim()
    }

    companion object {
        private const val PREFS_NAME = "pocket_user_auth_prefs"
        private const val KEY_IS_REGISTERED = "is_registered"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_MOBILE_NUMBER = "mobile_number"
        private const val KEY_BACKUP_EMAIL = "backup_email"
        private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        private const val KEY_SECURITY_PIN = "security_pin"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_LAST_BACKUP_SENT_AT = "last_backup_sent_at"

        private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

        fun isValidMobile(mobile: String): Boolean {
            val digitsOnly = mobile.filter { it.isDigit() }
            // Accepts standard 10-digit mobile numbers or 10-14 digits when country code (+91 / +880) is included
            return digitsOnly.length in 10..14
        }

        fun isValidEmail(email: String): Boolean {
            val clean = email.trim()
            return clean.isNotEmpty() && EMAIL_REGEX.matches(clean)
        }

        fun isValidPin(pin: String): Boolean {
            val clean = pin.trim()
            return clean.length == 4 && clean.all { it.isDigit() }
        }

        fun isBiometricHardwareAvailable(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        (context.packageManager.hasSystemFeature(PackageManager.FEATURE_FACE) ||
                            context.packageManager.hasSystemFeature(PackageManager.FEATURE_IRIS)))
            } else {
                false
            }
        }

        fun promptBiometricUnlock(
            activity: Activity,
            onSuccess: () -> Unit,
            onErrorOrCancel: (String?) -> Unit = {}
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val prompt = android.hardware.biometrics.BiometricPrompt.Builder(activity)
                        .setTitle("Unlock Pocket Manager")
                        .setSubtitle("Verify with fingerprint or biometric sensor")
                        .setDescription("Or tap 'Use 4-Digit PIN' to enter your security PIN")
                        .setNegativeButton("Use 4-Digit PIN", activity.mainExecutor) { _, _ ->
                            onErrorOrCancel(null)
                        }
                        .build()

                    prompt.authenticate(
                        CancellationSignal(),
                        activity.mainExecutor,
                        object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(
                                result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?
                            ) {
                                super.onAuthenticationSucceeded(result)
                                onSuccess()
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                                super.onAuthenticationError(errorCode, errString)
                                onErrorOrCancel(errString?.toString())
                            }
                        }
                    )
                } catch (e: Exception) {
                    onErrorOrCancel(e.message)
                }
            } else {
                onErrorOrCancel("Biometric prompt requires Android 9+")
            }
        }

        @Volatile
        private var INSTANCE: UserAuthManager? = null

        fun getInstance(context: Context): UserAuthManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: UserAuthManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
