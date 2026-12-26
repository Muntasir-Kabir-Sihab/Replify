package com.adveriumlab.replify.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.adveriumlab.replify.BuildConfig

/** Keeps the server address and sign-in tokens on the phone, encrypted when the phone supports it. */
class Store(context: Context) {

    private val prefs: SharedPreferences = open(context.applicationContext)

    var server: String
        get() = prefs.getString("server", null) ?: BuildConfig.DEFAULT_SERVER
        set(value) = prefs.edit().putString("server", value.trim().trimEnd('/')).apply()

    var accessToken: String?
        get() = prefs.getString("access", null)
        set(value) = prefs.edit().putString("access", value).apply()

    var refreshToken: String?
        get() = prefs.getString("refresh", null)
        set(value) = prefs.edit().putString("refresh", value).apply()

    var userName: String?
        get() = prefs.getString("user_name", null)
        set(value) = prefs.edit().putString("user_name", value).apply()

    var userEmail: String?
        get() = prefs.getString("user_email", null)
        set(value) = prefs.edit().putString("user_email", value).apply()

    var userRole: String?
        get() = prefs.getString("user_role", null)
        set(value) = prefs.edit().putString("user_role", value).apply()

    /** system, light or dark. Saved on the account too, so the web app and Admin use the same look. */
    var theme: String
        get() = prefs.getString("theme", null) ?: "system"
        set(value) = prefs.edit().putString("theme", value).apply()

    val signedIn: Boolean get() = !refreshToken.isNullOrBlank()

    fun clearSession() {
        prefs.edit().remove("access").remove("refresh").remove("user_name").remove("user_email").remove("user_role").apply()
    }

    companion object {
        private fun open(context: Context): SharedPreferences = try {
            val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context,
                "replify_secure",
                key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e: Exception) {
            // Some phones have a broken keystore; fall back to the app's private storage.
            context.getSharedPreferences("replify_plain", Context.MODE_PRIVATE)
        }
    }
}
