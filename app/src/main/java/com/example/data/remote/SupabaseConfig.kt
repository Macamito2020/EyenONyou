package com.example.data.remote

import com.example.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.serialization.json.Json
import java.net.URI

/**
 * Provides the Supabase client configured exclusively from BuildConfig values injected via .env.
 * Never hardcodes credentials and never accepts a service_role key in the client app.
 */
object SupabaseConfig {

    const val OAUTH_SCHEME = "eyeonyou"
    const val OAUTH_HOST = "login-callback"

    private val rawUrl: String
        get() = runCatching { BuildConfig.SUPABASE_URL.trim() }.getOrDefault("")

    private val rawAnonKey: String
        get() = runCatching { BuildConfig.SUPABASE_ANON_KEY.trim() }.getOrDefault("")

    val isConfigured: Boolean
        get() {
            val url = rawUrl
            val key = rawAnonKey
            if (url.isBlank() || key.isBlank()) return false
            if (url.contains("YOUR_PROJECT_REF", ignoreCase = true)) return false
            if (key.contains("YOUR_SUPABASE_ANON_KEY", ignoreCase = true)) return false
            if (key.contains("service_role", ignoreCase = true)) return false
            val uri = runCatching { URI(url) }.getOrNull() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }

    val configurationErrorMessage: String?
        get() {
            val url = rawUrl
            val key = rawAnonKey
            return when {
                url.isBlank() || url.contains("YOUR_PROJECT_REF", ignoreCase = true) ->
                    "SUPABASE_URL não configurado. Defina SUPABASE_URL e SUPABASE_ANON_KEY no painel Secrets (ou .env)."
                key.isBlank() || key.contains("YOUR_SUPABASE_ANON_KEY", ignoreCase = true) ->
                    "SUPABASE_ANON_KEY não configurado. Defina a chave anon pública no painel Secrets (ou .env)."
                key.contains("service_role", ignoreCase = true) ->
                    "Nunca use a chave service_role no app Android. Utilize apenas a chave anon pública."
                runCatching { URI(url) }.getOrNull()?.scheme?.equals("https", ignoreCase = true) != true ->
                    "SUPABASE_URL inválido. Deve começar com https://."
                else -> null
            }
        }

    @Volatile
    private var cachedClient: SupabaseClient? = null

    fun clientOrNull(): SupabaseClient? {
        if (!isConfigured) return null
        return cachedClient ?: synchronized(this) {
            cachedClient ?: createSupabaseClient(
                supabaseUrl = rawUrl,
                supabaseKey = rawAnonKey
            ) {
                httpEngine = OkHttp.create()
                defaultSerializer = KotlinXSerializer(
                    Json {
                        ignoreUnknownKeys = true
                        encodeDefaults = true
                        explicitNulls = false
                    }
                )
                install(Auth) {
                    flowType = FlowType.PKCE
                    scheme = OAUTH_SCHEME
                    host = OAUTH_HOST
                }
                install(Postgrest)
                install(Realtime)
                install(Storage)
            }.also { cachedClient = it }
        }
    }
}
