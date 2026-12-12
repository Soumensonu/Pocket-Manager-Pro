package com.example.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.CancellationSignal
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope

enum class AppLockTimeout(
    val seconds: Int,
    val label: String,
    val shortLabel: String
) {
    IMMEDIATELY(0, "Immediately", "Immediate"),
    SECONDS_30(30, "30 Seconds", "30 sec"),
    MINUTE_1(60, "1 Minute", "1 min"),
    MINUTES_5(300, "5 Minutes", "5 min");

    companion object {
        fun fromSeconds(seconds: Int): AppLockTimeout =
            entries.firstOrNull { it.seconds == seconds } ?: SECONDS_30
    }
}

data class UserAuthState(
    val isRegistered: Boolean = false,
    val userName: String = "",
    val mobileNumber: String = "",
    val backupEmail: String = "",
    val appLockEnabled: Boolean = false,
    val securityPin: String = "",
    val biometricEnabled: Boolean = true,
    val appLockTimeoutSeconds: Int = AppLockTimeout.SECONDS_30.seconds,
    val lastBackupSentAt: String = "",
    val lastDriveBackupAt: String = "",
    val isGoogleConnected: Boolean = false,
    val googleDisplayName: String = "",
    val googleEmail: String = "",
    val googlePhotoUrl: String = ""
) {
    val hasValidPin: Boolean
        get() = securityPin.length == 4 && securityPin.all { it.isDigit() }

    val appLockTimeout: AppLockTimeout
        get() = AppLockTimeout.fromSeconds(appLockTimeoutSeconds)
}

class UserAuthManager private constructor(private val appContext: Context) {
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getAuthState(): UserAuthState {
        val pin = prefs.getString(KEY_SECURITY_PIN, "").orEmpty()
        val lockEnabled = prefs.getBoolean(KEY_APP_LOCK_ENABLED, false) && pin.length == 4
        val gEmail = prefs.getString(KEY_GOOGLE_EMAIL, "").orEmpty()
        val gConnected = prefs.getBoolean(KEY_IS_GOOGLE_CONNECTED, false) && gEmail.isNotBlank()
        return UserAuthState(
            isRegistered = prefs.getBoolean(KEY_IS_REGISTERED, false),
            userName = prefs.getString(KEY_USER_NAME, "").orEmpty(),
            mobileNumber = prefs.getString(KEY_MOBILE_NUMBER, "").orEmpty(),
            backupEmail = prefs.getString(KEY_BACKUP_EMAIL, "").orEmpty(),
            appLockEnabled = lockEnabled,
            securityPin = pin,
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true),
            appLockTimeoutSeconds = prefs.getInt(KEY_APP_LOCK_TIMEOUT_SECONDS, AppLockTimeout.SECONDS_30.seconds),
            lastBackupSentAt = prefs.getString(KEY_LAST_BACKUP_SENT_AT, "").orEmpty(),
            lastDriveBackupAt = prefs.getString(KEY_LAST_DRIVE_BACKUP_AT, "").orEmpty(),
            isGoogleConnected = gConnected,
            googleDisplayName = prefs.getString(KEY_GOOGLE_DISPLAY_NAME, "").orEmpty(),
            googleEmail = gEmail,
            googlePhotoUrl = prefs.getString(KEY_GOOGLE_PHOTO_URL, "").orEmpty()
        )
    }

    @Synchronized
    fun saveGoogleAccount(
        displayName: String,
        email: String,
        photoUrl: String
    ): UserAuthState {
        val current = getAuthState()
        val cleanDisplay = displayName.trim()
        val cleanEmail = email.trim()
        val effectiveUserName = current.userName.ifBlank {
            cleanDisplay.ifBlank { cleanEmail.substringBefore('@') }
        }
        val effectiveBackupEmail = cleanEmail.ifBlank { current.backupEmail }

        prefs.edit()
            .putBoolean(KEY_IS_GOOGLE_CONNECTED, cleanEmail.isNotBlank())
            .putString(KEY_GOOGLE_DISPLAY_NAME, cleanDisplay)
            .putString(KEY_GOOGLE_EMAIL, cleanEmail)
            .putString(KEY_GOOGLE_PHOTO_URL, photoUrl.trim())
            .putString(KEY_USER_NAME, effectiveUserName)
            .putString(KEY_BACKUP_EMAIL, effectiveBackupEmail)
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun clearGoogleAccountState(): UserAuthState {
        prefs.edit()
            .putBoolean(KEY_IS_GOOGLE_CONNECTED, false)
            .putString(KEY_GOOGLE_DISPLAY_NAME, "")
            .putString(KEY_GOOGLE_EMAIL, "")
            .putString(KEY_GOOGLE_PHOTO_URL, "")
            .apply()
        return getAuthState()
    }

    fun disconnectGoogleAccount(
        context: Context,
        onComplete: (UserAuthState) -> Unit = {}
    ) {
        val updated = clearGoogleAccountState()
        try {
            buildGoogleSignInClient(context).signOut().addOnCompleteListener {
                onComplete(updated)
            }
        } catch (_: Exception) {
            onComplete(updated)
        }
    }

    @Synchronized
    fun updateLastBackupSentAt(timestamp: String): UserAuthState {
        prefs.edit()
            .putString(KEY_LAST_BACKUP_SENT_AT, timestamp.trim())
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun updateLastDriveBackupAt(timestamp: String): UserAuthState {
        prefs.edit()
            .putString(KEY_LAST_DRIVE_BACKUP_AT, timestamp.trim())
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
        val current = getAuthState()
        val cleanPin = pin.trim()
        val hasPin = isValidPin(cleanPin)
        val lockOn = enableAppLock && hasPin
        val effectiveName = name.trim().ifBlank { current.userName }
        val effectiveEmail = backupEmail.trim().ifBlank { current.backupEmail }

        val editor = prefs.edit()
            .putBoolean(KEY_IS_REGISTERED, true)
            .putString(KEY_USER_NAME, effectiveName)
            .putString(KEY_MOBILE_NUMBER, mobile.trim())
            .putString(KEY_BACKUP_EMAIL, effectiveEmail)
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
    fun setAppLockTimeoutSeconds(seconds: Int): UserAuthState {
        val valid = AppLockTimeout.fromSeconds(seconds).seconds
        prefs.edit()
            .putInt(KEY_APP_LOCK_TIMEOUT_SECONDS, valid)
            .apply()
        return getAuthState()
    }

    @Synchronized
    fun setLastBackgroundedTimestamp(timestampMs: Long) {
        prefs.edit()
            .putLong(KEY_LAST_BACKGROUNDED_MS, timestampMs)
            .apply()
    }

    @Synchronized
    fun getLastBackgroundedTimestamp(): Long {
        return prefs.getLong(KEY_LAST_BACKGROUNDED_MS, 0L)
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
        private const val KEY_APP_LOCK_TIMEOUT_SECONDS = "app_lock_timeout_seconds"
        private const val KEY_LAST_BACKGROUNDED_MS = "last_backgrounded_ms"
        private const val KEY_LAST_BACKUP_SENT_AT = "last_backup_sent_at"
        private const val KEY_LAST_DRIVE_BACKUP_AT = "last_drive_backup_at"
        private const val KEY_IS_GOOGLE_CONNECTED = "is_google_connected"
        private const val KEY_GOOGLE_DISPLAY_NAME = "google_display_name"
        private const val KEY_GOOGLE_EMAIL = "google_email"
        private const val KEY_GOOGLE_PHOTO_URL = "google_photo_url"

        const val DRIVE_APPFOLDER_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

        private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

        fun buildGoogleSignInClient(context: Context): GoogleSignInClient {
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestProfile()
                .build()
            return GoogleSignIn.getClient(context, gso)
        }

        fun buildDriveGoogleSignInClient(context: Context): GoogleSignInClient {
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestProfile()
                .requestScopes(Scope(DRIVE_APPFOLDER_SCOPE))
                .build()
            return GoogleSignIn.getClient(context, gso)
        }

        fun hasDriveAppDataPermission(context: Context): Boolean {
            val account = GoogleSignIn.getLastSignedInAccount(context) ?: return false
            return GoogleSignIn.hasPermissions(account, Scope(DRIVE_APPFOLDER_SCOPE))
        }

        fun parseGoogleSignInIntent(data: Intent?): Result<GoogleSignInAccount> {
            return try {
                val task = GoogleSignIn.getSignedInAccountFromIntent(data)
                val account = task.getResult(ApiException::class.java)
                if (account != null && !account.email.isNullOrBlank()) {
                    Result.success(account)
                } else {
                    Result.failure(IllegalStateException("Could not retrieve Google email from account"))
                }
            } catch (e: ApiException) {
                val msg = when (e.statusCode) {
                    12501 -> "Google Sign-In cancelled"
                    12500 -> "Google Sign-In failed — check OAuth consent screen test users in Google Cloud Console"
                    10 -> "Google OAuth config mismatch (Code 10) — register SHA-1 12:9C:05:9F:D9:FE:72:AE:F1:34:56:7C:60:23:7F:4F:1A:F0:FC:6D in Google Cloud Console"
                    7 -> "Network error — check your internet connection and try again"
                    else -> "Google Sign-In error (Code ${e.statusCode})"
                }
                Result.failure(IllegalStateException(msg, e))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        fun isValidMobile(mobile: String): Boolean {
            val digitsOnly = mobile.filter { it.isDigit() }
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
