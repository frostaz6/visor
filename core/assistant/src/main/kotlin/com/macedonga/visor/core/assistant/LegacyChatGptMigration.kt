package com.macedonga.visor.core.assistant

import android.content.Context
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/**
 * One-time migration from frostaz6's early ChatGPT-plan Visor fork (1.4.9 / 2.1.1).
 *
 * The original integration stored a single JSON profile encrypted with an
 * Android Keystore AES-GCM key. Modern upstream Visor keeps the same OAuth
 * registration in the official ChatGptPlan shared preferences. Never overwrite
 * an existing official login, create another OAuth registration, or delete the
 * recoverable legacy profile.
 */
internal object LegacyChatGptMigration {
    fun run(context: Context, target: android.content.SharedPreferences, store: AssistantConfigStore) {
        if (target.contains("client_id") || target.contains("access") || target.contains("refresh")) return
        val old = context.getSharedPreferences("chatgpt_plan_auth", Context.MODE_PRIVATE)
        val encoded = old.getString("profile_encrypted", null)?.takeIf(String::isNotEmpty) ?: return
        val profile = runCatching {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = keyStore.getKey("visor_chatgpt_plan_v1", null) as? SecretKey
                ?: return@runCatching null
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            if (bytes.size <= 12) return@runCatching null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            JSONObject(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8))
        }.getOrNull() ?: return
        val client = profile.optString("client_id")
        val access = profile.optString("access_token")
        val refresh = profile.optString("refresh_token")
        val email = profile.optString("email")
        val scopes = profile.optString("scope").split(' ')
        if (!client.startsWith("oaiapp_") || access.isBlank() || refresh.isBlank() ||
            email.isBlank() || "chatgpt.tokens.use.direct" !in scopes) return

        val writer = target.edit()
            .putString("client_id", client)
            .putString("access", access)
            .putString("refresh", refresh)
            .putString("email", email)
            .putLong("expires_at", profile.optLong("expires_at"))
        old.getString("host_id", null)?.takeIf(String::isNotBlank)
            ?.let { writer.putString("host_id", it) }
        profile.optString("id_token").takeIf(String::isNotBlank)
            ?.let { writer.putString("id_token", it) }
        if (!writer.commit()) return
        // The former enum name was CHATGPT_PLAN; upstream now calls it CHATGPT.
        store.update { it.copy(provider = Provider.CHATGPT, chatGpt = email) }
    }
}
