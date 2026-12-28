package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.model.Camera
import com.example.data.model.Event
import com.example.data.model.Resident
import com.example.data.model.ResidentFace
import com.example.data.model.Store
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.time.Duration.Companion.hours

class SupabaseNotConfiguredException(message: String) : IllegalStateException(message)
class NoInternetException(message: String) : IOException(message)

/**
 * Wraps Supabase Auth, Postgrest, Storage, and Realtime for the existing EyeOnYou tables:
 * stores, store_members, cameras, camera_secrets, residents, resident_faces, events, alert_contacts.
 * Never uses service_role and always sends store_id on store-scoped records.
 */
class SupabaseSurveillanceRepository(private val context: Context) {

    private var activeRealtimeChannel: RealtimeChannel? = null
    private var realtimeJobs: List<Job> = emptyList()

    val isConfigured: Boolean
        get() = SupabaseConfig.isConfigured

    val sessionStatus: Flow<SessionStatus>
        get() = SupabaseConfig.clientOrNull()?.auth?.sessionStatus ?: emptyFlow()

    fun isNetworkAvailable(): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun requireClient(): SupabaseClient {
        return SupabaseConfig.clientOrNull()
            ?: throw SupabaseNotConfiguredException(
                SupabaseConfig.configurationErrorMessage
                    ?: "Supabase não está configurado. Adicione SUPABASE_URL e SUPABASE_ANON_KEY no .env / Secrets."
            )
    }

    private fun requireOnlineClient(): SupabaseClient {
        val client = requireClient()
        if (!isNetworkAvailable()) {
            throw NoInternetException("Sem ligação à internet. Verifique o Wi-Fi ou dados móveis e tente novamente.")
        }
        return client
    }

    fun currentUserId(): String? = runCatching {
        SupabaseConfig.clientOrNull()?.auth?.currentUserOrNull()?.id
    }.getOrNull()

    fun currentUserEmail(): String? = runCatching {
        SupabaseConfig.clientOrNull()?.auth?.currentUserOrNull()?.email
    }.getOrNull()

    suspend fun awaitSessionInitialization() {
        val client = SupabaseConfig.clientOrNull() ?: return
        runCatching { client.auth.awaitInitialization() }
    }

    // =========================================================================
    // Auth
    // =========================================================================
    suspend fun signIn(email: String, password: String): Result<String> = runCatching {
        val client = requireOnlineClient()
        client.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        client.auth.currentUserOrNull()?.email ?: email.trim()
    }

    suspend fun signInWithGoogle(): Result<Unit> = runCatching {
        val client = requireOnlineClient()
        // Opens the system browser with PKCE flow and redirects back to eyeonyou://login-callback.
        // No Google Client Secret is stored in the app — it stays strictly in the Supabase dashboard.
        client.auth.signInWith(Google)
    }

    suspend fun signUpAndCreateStore(
        storeName: String,
        location: String,
        email: String,
        password: String
    ): Result<Store?> = runCatching {
        val client = requireOnlineClient()
        client.auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        val user = client.auth.currentUserOrNull()
        if (user != null) {
            resolveOrCreateStoreViaRpc(storeName = storeName.trim(), fallbackLocation = location.trim())
                .getOrThrow()
        } else {
            // Email confirmation enabled in Supabase project; user must verify email before signing in
            null
        }
    }

    suspend fun signOut() {
        unsubscribeRealtime()
        runCatching {
            SupabaseConfig.clientOrNull()?.auth?.signOut()
        }
    }

    // =========================================================================
    // Store resolution: query store_members; if missing, call RPC create_store(p_name)
    // =========================================================================
    suspend fun resolveOrCreateStoreViaRpc(
        storeName: String = "Minha Loja",
        fallbackLocation: String = ""
    ): Result<Store> = runCatching {
        val client = requireOnlineClient()
        val userId = client.auth.currentUserOrNull()?.id
            ?: throw IllegalStateException("Sessão expirada. Inicie sessão novamente.")

        var members = client.from("store_members")
            .select {
                filter { eq("user_id", userId) }
                order("store_id", Order.ASCENDING)
            }
            .decodeList<StoreMemberDto>()

        if (members.isEmpty()) {
            // No membership found — call RPC create_store(p_name)
            val finalName = storeName.trim().ifBlank { "Minha Loja" }
            client.postgrest.rpc(
                function = "create_store",
                parameters = buildJsonObject {
                    put("p_name", finalName)
                }
            )
            // Re-read store_members so store_id reflects the server-side RPC result
            members = client.from("store_members")
                .select {
                    filter { eq("user_id", userId) }
                    order("store_id", Order.ASCENDING)
                }
                .decodeList<StoreMemberDto>()
        }

        val storeId = members.firstOrNull()?.storeId
            ?: throw IllegalStateException("Não foi possível obter o store_id em store_members após create_store().")

        val stores = client.from("stores")
            .select {
                filter { eq("id", storeId) }
            }
            .decodeList<StoreDto>()

        stores.firstOrNull()?.toEntity()
            ?: Store(id = storeId, name = storeName.ifBlank { "Minha Loja" }, location = fallbackLocation)
    }

    // =========================================================================
    // Cameras + camera_secrets (RTSP URL lives in camera_secrets)
    // =========================================================================
    suspend fun fetchCameras(storeId: Long): Result<List<Camera>> = runCatching {
        val client = requireOnlineClient()
        val cameraDtos = client.from("cameras")
            .select {
                filter { eq("store_id", storeId) }
                order("name", Order.ASCENDING)
            }
            .decodeList<CameraDto>()

        val secretDtos = client.from("camera_secrets")
            .select {
                filter { eq("store_id", storeId) }
            }
            .decodeList<CameraSecretDto>()

        val rtspByCameraId = secretDtos.associate { it.cameraId to it.rtspUrl }
        cameraDtos.map { dto ->
            dto.toEntity(rtspUrlFromSecret = rtspByCameraId[dto.id ?: -1L].orEmpty())
        }
    }

    suspend fun insertCamera(camera: Camera, storeId: Long): Result<Camera> = runCatching {
        val client = requireOnlineClient()
        val created = client.from("cameras")
            .insert(CameraDto.fromEntity(camera, storeId)) { select() }
            .decodeSingle<CameraDto>()
        val createdId = created.id ?: throw IllegalStateException("Resposta sem id ao criar câmara.")

        val rtspUrl = camera.rtspUrl.trim()
        if (rtspUrl.isNotBlank()) {
            client.from("camera_secrets")
                .upsert(
                    CameraSecretDto(
                        storeId = storeId,
                        cameraId = createdId,
                        rtspUrl = rtspUrl
                    )
                ) {
                    onConflict = "camera_id"
                }
        }
        created.toEntity(rtspUrlFromSecret = rtspUrl)
    }

    suspend fun updateCamera(camera: Camera, storeId: Long): Result<Camera> = runCatching {
        val client = requireOnlineClient()
        val updated = client.from("cameras")
            .update(CameraDto.fromEntity(camera, storeId, includeId = true)) {
                filter {
                    eq("id", camera.id)
                    eq("store_id", storeId)
                }
                select()
            }
            .decodeSingle<CameraDto>()

        val rtspUrl = camera.rtspUrl.trim()
        if (rtspUrl.isNotBlank()) {
            client.from("camera_secrets")
                .upsert(
                    CameraSecretDto(
                        storeId = storeId,
                        cameraId = camera.id,
                        rtspUrl = rtspUrl
                    )
                ) {
                    onConflict = "camera_id"
                }
        }
        updated.toEntity(rtspUrlFromSecret = rtspUrl)
    }

    suspend fun deleteCamera(cameraId: Long, storeId: Long): Result<Unit> = runCatching {
        val client = requireOnlineClient()
        client.from("camera_secrets").delete {
            filter {
                eq("camera_id", cameraId)
                eq("store_id", storeId)
            }
        }
        client.from("cameras").delete {
            filter {
                eq("id", cameraId)
                eq("store_id", storeId)
            }
        }
    }

    // =========================================================================
    // Events (read + insert only — events are NEVER deleted in the app)
    // =========================================================================
    suspend fun fetchEvents(storeId: Long): Result<List<Event>> = runCatching {
        val client = requireOnlineClient()
        client.from("events")
            .select {
                filter { eq("store_id", storeId) }
                order("timestamp", Order.DESCENDING)
                limit(200)
            }
            .decodeList<EventDto>()
            .map { it.toEntity() }
    }

    suspend fun insertEvent(event: Event, storeId: Long): Result<Event> = runCatching {
        val client = requireOnlineClient()
        client.from("events")
            .insert(EventDto.fromEntity(event, storeId)) { select() }
            .decodeSingle<EventDto>()
            .toEntity()
    }

    // =========================================================================
    // Alert Contacts (replaces non-existent alert_settings table)
    // =========================================================================
    suspend fun fetchAlertContacts(storeId: Long): Result<List<AlertContactDto>> = runCatching {
        val client = requireOnlineClient()
        client.from("alert_contacts")
            .select {
                filter { eq("store_id", storeId) }
                order("id", Order.ASCENDING)
            }
            .decodeList<AlertContactDto>()
    }

    suspend fun saveAlertContactEmails(storeId: Long, emailsCsv: String): Result<List<AlertContactDto>> = runCatching {
        val client = requireOnlineClient()
        val desiredEmails = emailsCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

        val existing = client.from("alert_contacts")
            .select {
                filter { eq("store_id", storeId) }
            }
            .decodeList<AlertContactDto>()

        val existingByLower = existing.associateBy { it.email.trim().lowercase() }
        val desiredLowerSet = desiredEmails.map { it.lowercase() }.toSet()

        // Delete removed contacts
        for (old in existing) {
            if (old.email.trim().lowercase() !in desiredLowerSet && old.id != null) {
                client.from("alert_contacts").delete {
                    filter {
                        eq("id", old.id)
                        eq("store_id", storeId)
                    }
                }
            }
        }

        // Insert new contacts
        for (email in desiredEmails) {
            if (email.lowercase() !in existingByLower) {
                client.from("alert_contacts").insert(
                    AlertContactDto(
                        storeId = storeId,
                        email = email,
                        isActive = true
                    )
                )
            }
        }

        client.from("alert_contacts")
            .select {
                filter { eq("store_id", storeId) }
                order("id", Order.ASCENDING)
            }
            .decodeList<AlertContactDto>()
    }

    // =========================================================================
    // Residents, Resident Faces & Private Storage (faces, videos)
    // Paths always follow: <store_id>/<filename>
    // =========================================================================
    suspend fun fetchResidents(storeId: Long): Result<List<Resident>> = runCatching {
        val client = requireOnlineClient()
        client.from("residents")
            .select {
                filter { eq("store_id", storeId) }
                order("name", Order.ASCENDING)
            }
            .decodeList<ResidentDto>()
            .map { it.toEntity() }
    }

    suspend fun insertResident(storeId: Long, name: String): Result<Resident> = runCatching {
        val client = requireOnlineClient()
        client.from("residents")
            .insert(ResidentDto(storeId = storeId, name = name.trim())) {
                select()
            }
            .decodeSingle<ResidentDto>()
            .toEntity()
    }

    suspend fun updateResident(residentId: Long, storeId: Long, name: String): Result<Resident> = runCatching {
        val client = requireOnlineClient()
        client.from("residents")
            .update(ResidentDto(id = residentId, storeId = storeId, name = name.trim())) {
                filter {
                    eq("id", residentId)
                    eq("store_id", storeId)
                }
                select()
            }
            .decodeSingle<ResidentDto>()
            .toEntity()
    }

    suspend fun deleteResident(residentId: Long, storeId: Long): Result<Unit> = runCatching {
        val client = requireOnlineClient()
        client.from("residents").delete {
            filter {
                eq("id", residentId)
                eq("store_id", storeId)
            }
        }
    }

    suspend fun fetchResidentFaces(storeId: Long): Result<List<ResidentFace>> = runCatching {
        val client = requireOnlineClient()
        client.from("resident_faces")
            .select {
                filter { eq("store_id", storeId) }
                order("id", Order.ASCENDING)
            }
            .decodeList<ResidentFaceDto>()
            .map { it.toEntity() }
    }

    suspend fun insertResidentFace(
        storeId: Long,
        residentId: Long,
        imagePath: String,
        embedding: FloatArray
    ): Result<ResidentFace> = runCatching {
        val client = requireOnlineClient()
        client.from("resident_faces")
            .insert(
                ResidentFaceDto(
                    storeId = storeId,
                    residentId = residentId,
                    imagePath = imagePath,
                    embedding = embedding.toList()
                )
            ) {
                select()
            }
            .decodeSingle<ResidentFaceDto>()
            .toEntity()
    }

    suspend fun uploadFaceImage(storeId: Long, fileName: String, jpegBytes: ByteArray): Result<String> = runCatching {
        val client = requireOnlineClient()
        val path = "$storeId/$fileName"
        client.storage.from("faces").upload(path, jpegBytes) {
            upsert = true
            contentType = ContentType.Image.JPEG
        }
        path
    }

    suspend fun createSignedFaceUrl(imagePath: String): Result<String> = runCatching {
        val client = requireOnlineClient()
        client.storage.from("faces").createSignedUrl(path = imagePath, expiresIn = 1.hours)
    }

    suspend fun deleteFaceImages(paths: List<String>): Result<Unit> = runCatching {
        if (paths.isEmpty()) return@runCatching
        val client = requireOnlineClient()
        client.storage.from("faces").delete(paths)
    }

    suspend fun uploadUnknownFaceVideo(storeId: Long, fileName: String, videoFile: File): Result<String> = runCatching {
        val client = requireOnlineClient()
        val path = "$storeId/$fileName"
        val bytes = videoFile.readBytes()
        client.storage.from("videos").upload(path, bytes) {
            upsert = true
            contentType = ContentType.Video.MP4
        }
        path
    }

    // =========================================================================
    // Realtime subscription ONLY on events (other screens reload on open & after writes)
    // =========================================================================
    suspend fun subscribeToEventsRealtime(
        storeId: Long,
        scope: CoroutineScope,
        onEventsChanged: suspend () -> Unit,
        onRealtimeError: (String) -> Unit
    ) {
        val client = SupabaseConfig.clientOrNull() ?: return
        if (!isNetworkAvailable()) return

        unsubscribeRealtime()
        try {
            val channel = client.channel("store_${storeId}_events")
            val eventsJob = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "events"
            }.onEach {
                onEventsChanged()
            }.launchIn(scope)

            channel.subscribe()
            activeRealtimeChannel = channel
            realtimeJobs = listOf(eventsJob)
        } catch (e: Exception) {
            onRealtimeError("Erro Realtime em events: ${mapError(e)}")
        }
    }

    suspend fun unsubscribeRealtime() {
        realtimeJobs.forEach { it.cancel() }
        realtimeJobs = emptyList()
        val ch = activeRealtimeChannel
        activeRealtimeChannel = null
        if (ch != null) {
            runCatching {
                SupabaseConfig.clientOrNull()?.realtime?.removeChannel(ch)
            }
        }
    }

    // =========================================================================
    // Real error messages — never swallow Supabase / Postgrest / RLS details
    // =========================================================================
    fun mapError(error: Throwable?): String {
        if (error == null) return "Ocorreu um erro inesperado."
        if (error is SupabaseNotConfiguredException) return error.message ?: "Supabase não configurado."
        if (error is NoInternetException) return error.message ?: "Sem ligação à internet."
        if (error is UnknownHostException || error is ConnectException || error is SocketTimeoutException) {
            return "Sem ligação à internet ou servidor inacessível (${error.message ?: "rede indisponível"})."
        }
        val msg = error.message.orEmpty().trim()
        val lower = msg.lowercase()
        return when {
            lower.contains("invalid login credentials") || lower.contains("invalid_credentials") ->
                "E-mail ou palavra-passe incorretos. ($msg)"
            lower.contains("email not confirmed") ->
                "Confirme o seu e-mail na caixa de entrada antes de entrar. ($msg)"
            lower.contains("user already registered") || lower.contains("already been registered") ->
                "Este e-mail já está registado. Tente iniciar sessão. ($msg)"
            lower.contains("row-level security") || lower.contains("permission denied") ->
                "Permissão negada no Supabase (RLS/grant): $msg"
            msg.isNotBlank() -> msg
            else -> error.javaClass.simpleName
        }
    }
}
