package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.model.*
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseSurveillanceRepository
import com.example.data.repository.SurveillanceRepository
import com.example.network.OnvifClient
import com.example.network.OnvifConnectResult
import com.example.network.OnvifDiscoveryClient
import com.example.security.SecureCredentialStore
import com.example.ui.alerts.AlertSoundPlayer
import com.example.ui.components.AppToastMessage
import com.example.vision.LocalFaceMatcher
import com.example.vision.ModelDownloadState
import com.example.vision.OpenCvFaceEngine
import com.example.vision.OpenCvModelManager
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class SurveillanceViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getDatabase(application)
    private val credentialStore = SecureCredentialStore(application)
    private val repository = SurveillanceRepository(
        database.storeDao(),
        database.cameraDao(),
        database.personDao(),
        database.zoneDao(),
        database.eventDao(),
        database.alertSettingsDao(),
        database.residentDao(),
        database.residentFaceDao()
    )
    private val remote = SupabaseSurveillanceRepository(application)

    // Auth & configuration state
    val isSupabaseConfigured: Boolean
        get() = SupabaseConfig.isConfigured

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _isGuestMode = MutableStateFlow(false)
    val isGuestMode: StateFlow<Boolean> = _isGuestMode.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _currentUserEmail = MutableStateFlow("")
    val currentUserEmail: StateFlow<String> = _currentUserEmail.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _authNotice = MutableStateFlow<String?>(null)
    val authNotice: StateFlow<String?> = _authNotice.asStateFlow()

    // Remote sync status
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    // UI-only feedback states (toast shown ONLY after Supabase confirmation or error)
    private val _toastMessage = MutableStateFlow<AppToastMessage?>(null)
    val toastMessage: StateFlow<AppToastMessage?> = _toastMessage.asStateFlow()

    private val _isLoadingDashboard = MutableStateFlow(false)
    val isLoadingDashboard: StateFlow<Boolean> = _isLoadingDashboard.asStateFlow()

    private val _isLoadingCameras = MutableStateFlow(false)
    val isLoadingCameras: StateFlow<Boolean> = _isLoadingCameras.asStateFlow()

    private val _isLoadingResidents = MutableStateFlow(false)
    val isLoadingResidents: StateFlow<Boolean> = _isLoadingResidents.asStateFlow()

    private val _isLoadingEvents = MutableStateFlow(false)
    val isLoadingEvents: StateFlow<Boolean> = _isLoadingEvents.asStateFlow()

    private val _isSavingCamera = MutableStateFlow(false)
    val isSavingCamera: StateFlow<Boolean> = _isSavingCamera.asStateFlow()

    private val _isSavingSettings = MutableStateFlow(false)
    val isSavingSettings: StateFlow<Boolean> = _isSavingSettings.asStateFlow()

    fun clearToast() {
        _toastMessage.value = null
    }

    private fun showSuccessToast(text: String) {
        _toastMessage.value = AppToastMessage(text = text, isError = false)
    }

    private fun showErrorToast(text: String) {
        _toastMessage.value = AppToastMessage(text = text, isError = true)
    }

    // Active Store (owned by the authenticated user in Supabase)
    private val _activeStore = MutableStateFlow<Store?>(null)
    val activeStore: StateFlow<Store?> = _activeStore.asStateFlow()

    private var syncedUserId: String? = null

    // Reactive UI streams backed by local Room cache synced from Supabase
    val cameras: StateFlow<List<Camera>> = repository.allCameras
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val events: StateFlow<List<Event>> = repository.allEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val persons: StateFlow<List<Person>> = repository.allPersons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val residentsWithFaces: StateFlow<List<ResidentWithFaces>> = combine(
        repository.allResidents,
        repository.allResidentFaces
    ) { residents, faces ->
        val byResident = faces.groupBy { it.residentId }
        residents.map { resident ->
            ResidentWithFaces(
                resident = resident,
                faces = byResident[resident.id].orEmpty()
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val modelDownloadState: StateFlow<ModelDownloadState> = OpenCvModelManager.state

    private val _isSavingResident = MutableStateFlow(false)
    val isSavingResident: StateFlow<Boolean> = _isSavingResident.asStateFlow()

    private val _residentError = MutableStateFlow<String?>(null)
    val residentError: StateFlow<String?> = _residentError.asStateFlow()

    private val _residentNotice = MutableStateFlow<String?>(null)
    val residentNotice: StateFlow<String?> = _residentNotice.asStateFlow()

    private val signedFaceUrlCache = mutableMapOf<String, String>()

    val alertSettings: StateFlow<AlertSettings?> = repository.alertSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Scanning state for cameras in WiFi network (real WS-Discovery)
    private val _isScanningWifi = MutableStateFlow(false)
    val isScanningWifi: StateFlow<Boolean> = _isScanningWifi.asStateFlow()

    private val _hasCompletedWifiScan = MutableStateFlow(false)
    val hasCompletedWifiScan: StateFlow<Boolean> = _hasCompletedWifiScan.asStateFlow()

    private val _discoveredWifiCameras = MutableStateFlow<List<DiscoveredCamera>>(emptyList())
    val discoveredWifiCameras: StateFlow<List<DiscoveredCamera>> = _discoveredWifiCameras.asStateFlow()

    // ONVIF camera tap onboarding state (asks user/password only if required)
    private val _onvifOnboardingState = MutableStateFlow<OnvifOnboardingState>(OnvifOnboardingState.Idle)
    val onvifOnboardingState: StateFlow<OnvifOnboardingState> = _onvifOnboardingState.asStateFlow()

    private var pendingOnvifCamera: DiscoveredCamera? = null
    private var pendingOnvifUsername: String? = null
    private var pendingOnvifPassword: String? = null
    private var pendingOnvifRtspUrl: String? = null
    private var pendingOnvifUsedAuth: Boolean = false

    // Active forbidden person alert shown on screen
    private val _activeForbiddenAlert = MutableStateFlow<ForbiddenAlert?>(null)
    val activeForbiddenAlert: StateFlow<ForbiddenAlert?> = _activeForbiddenAlert.asStateFlow()

    // Connection testing state
    private val _testConnectionState = MutableStateFlow<TestState>(TestState.Idle)
    val testConnectionState: StateFlow<TestState> = _testConnectionState.asStateFlow()

    // Email alert logs (displayed locally in Settings)
    private val _sentEmailAlerts = MutableStateFlow<List<EmailLog>>(emptyList())
    val sentEmailAlerts: StateFlow<List<EmailLog>> = _sentEmailAlerts.asStateFlow()

    // Local circular buffer status
    private val _storageUsedGb = MutableStateFlow(0.0f)
    val storageUsedGb: StateFlow<Float> = _storageUsedGb.asStateFlow()

    private val _totalStorageGb = MutableStateFlow(128.0f)
    val totalStorageGb: StateFlow<Float> = _totalStorageGb.asStateFlow()

    private val _recordingsCount = MutableStateFlow(0)
    val recordingsCount: StateFlow<Int> = _recordingsCount.asStateFlow()

    // Active selection for camera edit, details, etc.
    private val _selectedCameraId = MutableStateFlow<Long?>(null)
    val selectedCameraId: StateFlow<Long?> = _selectedCameraId.asStateFlow()

    // Auto-Connect on network configuration state
    private val _isAutoConnectEnabled = MutableStateFlow(true)
    val isAutoConnectEnabled: StateFlow<Boolean> = _isAutoConnectEnabled.asStateFlow()

    // Telescale Security Mesh configuration
    private val _isTelescaleEnabled = MutableStateFlow(true)
    val isTelescaleEnabled: StateFlow<Boolean> = _isTelescaleEnabled.asStateFlow()

    private val _telescaleIp = MutableStateFlow("100.64.120.45")
    val telescaleIp: StateFlow<String> = _telescaleIp.asStateFlow()

    private val _telescaleAuthKey = MutableStateFlow("")
    val telescaleAuthKey: StateFlow<String> = _telescaleAuthKey.asStateFlow()

    private val _telescaleStatus = MutableStateFlow("Sempre On")
    val telescaleStatus: StateFlow<String> = _telescaleStatus.asStateFlow()

    init {
        // Automatically download OpenCV YuNet + SFace ONNX models on first launch
        viewModelScope.launch {
            OpenCvModelManager.ensureModelsReady(getApplication())
        }
        viewModelScope.launch {
            if (!SupabaseConfig.isConfigured) {
                _authError.value = SupabaseConfig.configurationErrorMessage
                return@launch
            }
            remote.awaitSessionInitialization()
            val userEmail = remote.currentUserEmail()
            val userId = remote.currentUserId()
            if (userEmail != null) {
                syncedUserId = userId
                _currentUserEmail.value = userEmail
                _isLoggedIn.value = true
                syncStoreDataAndSubscribe()
            }
            remote.sessionStatus.collect { status ->
                if (status is SessionStatus.Authenticated) {
                    val sessionUser = status.session.user
                    val email = sessionUser?.email ?: remote.currentUserEmail().orEmpty()
                    val uid = sessionUser?.id ?: remote.currentUserId()
                    if (!_isGuestMode.value && (!(_isLoggedIn.value) || (uid != null && uid != syncedUserId))) {
                        syncedUserId = uid
                        _currentUserEmail.value = email
                        _isAuthLoading.value = false
                        _authError.value = null
                        _authNotice.value = null
                        _isLoggedIn.value = true
                        syncStoreDataAndSubscribe()
                    }
                }
            }
        }
    }

    fun retryModelDownload() {
        viewModelScope.launch {
            OpenCvModelManager.ensureModelsReady(getApplication())
        }
    }

    fun clearResidentMessages() {
        _residentError.value = null
        _residentNotice.value = null
    }

    // =========================================================================
    // Supabase Auth Actions
    // =========================================================================
    fun login(email: String, password: String) {
        _authError.value = null
        _authNotice.value = null

        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            _authError.value = "Por favor preencha todos os campos."
            return
        }
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            _authError.value = "Formato de e-mail inválido."
            return
        }
        if (password.length < 6) {
            _authError.value = "A senha deve ter no mínimo 6 caracteres."
            return
        }

        if (!SupabaseConfig.isConfigured) {
            _authError.value = SupabaseConfig.configurationErrorMessage
            return
        }

        viewModelScope.launch {
            _isAuthLoading.value = true
            val result = remote.signIn(cleanEmail, password)
            _isAuthLoading.value = false

            result.onSuccess { authenticatedEmail ->
                syncedUserId = remote.currentUserId()
                _isGuestMode.value = false
                _currentUserEmail.value = authenticatedEmail
                _isLoggedIn.value = true
                _syncError.value = null
                syncStoreDataAndSubscribe()
            }.onFailure { error ->
                _authError.value = remote.mapError(error)
            }
        }
    }

    fun loginWithGoogle() {
        _authError.value = null
        _authNotice.value = null

        if (!SupabaseConfig.isConfigured) {
            _authError.value = SupabaseConfig.configurationErrorMessage
            return
        }

        viewModelScope.launch {
            _isAuthLoading.value = true
            val result = remote.signInWithGoogle()
            _isAuthLoading.value = false

            result.onSuccess {
                _authNotice.value = "A abrir o navegador para iniciar sessão com Google..."
            }.onFailure { error ->
                _authError.value = remote.mapError(error)
            }
        }
    }

    fun onOAuthSessionEstablished(email: String? = null) {
        viewModelScope.launch {
            _isGuestMode.value = false
            _isAuthLoading.value = false
            _authError.value = null
            _authNotice.value = null
            _syncError.value = null

            val uid = remote.currentUserId()
            val resolvedEmail = email?.takeIf { it.isNotBlank() }
                ?: remote.currentUserEmail().orEmpty()

            if (_isLoggedIn.value && uid != null && uid == syncedUserId && _activeStore.value != null) {
                return@launch
            }
            syncedUserId = uid
            _currentUserEmail.value = resolvedEmail
            _isLoggedIn.value = true
            // Queries store_members and calls RPC create_store(p_name) if the user has no store yet
            syncStoreDataAndSubscribe()
        }
    }

    fun onOAuthCallbackError(message: String) {
        _isAuthLoading.value = false
        _authNotice.value = null
        _authError.value = "Falha ao entrar com Google: $message"
    }

    fun registerNewStore(storeName: String, location: String, adminEmail: String, password: String) {
        _authError.value = null
        _authNotice.value = null

        val cleanEmail = adminEmail.trim()
        if (storeName.isBlank() || location.isBlank() || cleanEmail.isBlank() || password.isBlank()) {
            _authError.value = "Por favor preencha todos os campos do registo."
            return
        }
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            _authError.value = "Formato de e-mail inválido."
            return
        }
        if (password.length < 6) {
            _authError.value = "A senha deve ter no mínimo 6 caracteres."
            return
        }

        if (!SupabaseConfig.isConfigured) {
            _authError.value = SupabaseConfig.configurationErrorMessage
            return
        }

        viewModelScope.launch {
            _isAuthLoading.value = true
            val result = remote.signUpAndCreateStore(storeName, location, cleanEmail, password)
            _isAuthLoading.value = false

            result.onSuccess { createdStore ->
                if (createdStore != null) {
                    syncedUserId = remote.currentUserId()
                    _isGuestMode.value = false
                    _activeStore.value = createdStore
                    _currentUserEmail.value = cleanEmail
                    _isLoggedIn.value = true
                    _syncError.value = null
                    syncStoreDataAndSubscribe(
                        defaultStoreName = storeName.trim(),
                        defaultStoreLocation = location.trim()
                    )
                } else {
                    _authNotice.value = "Conta criada! Confirme o seu e-mail na caixa de entrada e depois inicie sessão."
                }
            }.onFailure { error ->
                _authError.value = remote.mapError(error)
            }
        }
    }

    fun enterAsGuest() {
        viewModelScope.launch {
            remote.unsubscribeRealtime()
            repository.clearAllLocalCache()
            val guestStore = Store(
                id = GUEST_STORE_ID,
                name = "Modo Visitante",
                location = "Apenas neste dispositivo"
            )
            repository.replaceStores(listOf(guestStore))
            repository.saveAlertSettings(AlertSettings(id = 1L, emails = ""))
            _activeStore.value = guestStore
            syncedUserId = null
            _isGuestMode.value = true
            _isLoggedIn.value = true
            _currentUserEmail.value = "Visitante (Modo Local)"
            _authError.value = null
            _authNotice.value = null
            _syncError.value = null
            _isSyncing.value = false
            _sentEmailAlerts.value = emptyList()
            _discoveredWifiCameras.value = emptyList()
            _hasCompletedWifiScan.value = false
            _recordingsCount.value = 0
            _storageUsedGb.value = 0.0f
            signedFaceUrlCache.clear()
            _residentError.value = null
            _residentNotice.value = null
        }
    }

    fun logout() {
        viewModelScope.launch {
            val wasGuest = _isGuestMode.value
            remote.unsubscribeRealtime()
            if (!wasGuest) {
                remote.signOut()
            }
            repository.clearAllLocalCache()
            _activeStore.value = null
            syncedUserId = null
            _isGuestMode.value = false
            _isLoggedIn.value = false
            _currentUserEmail.value = ""
            _syncError.value = null
            _authError.value = null
            _authNotice.value = null
            _sentEmailAlerts.value = emptyList()
            _discoveredWifiCameras.value = emptyList()
            _hasCompletedWifiScan.value = false
            _recordingsCount.value = 0
            _storageUsedGb.value = 0.0f
            signedFaceUrlCache.clear()
            _residentError.value = null
            _residentNotice.value = null
        }
    }

    fun clearSyncError() {
        _syncError.value = null
    }

    fun retrySync() {
        if (_isGuestMode.value) return
        viewModelScope.launch {
            syncStoreDataAndSubscribe()
        }
    }

    // =========================================================================
    // Initial Sync & Realtime Subscription
    // =========================================================================
    private suspend fun syncStoreDataAndSubscribe(
        defaultStoreName: String = "Minha Loja",
        defaultStoreLocation: String = ""
    ) {
        if (!SupabaseConfig.isConfigured) {
            _syncError.value = SupabaseConfig.configurationErrorMessage
            return
        }
        if (!remote.isNetworkAvailable()) {
            _syncError.value = "Sem ligação à internet. Os dados serão atualizados quando voltar a ligar."
            return
        }

        _isSyncing.value = true
        _syncError.value = null

        val storeResult = remote.resolveOrCreateStoreViaRpc(
            storeName = defaultStoreName,
            fallbackLocation = defaultStoreLocation
        )

        storeResult.onFailure { error ->
            _isSyncing.value = false
            _syncError.value = remote.mapError(error)
            return
        }

        val store = storeResult.getOrThrow()
        _activeStore.value = store
        repository.replaceStores(listOf(store))

        val errors = mutableListOf<String>()

        remote.fetchCameras(store.id)
            .onSuccess { repository.replaceCameras(it) }
            .onFailure { errors += "cameras/camera_secrets: ${remote.mapError(it)}" }

        remote.fetchResidents(store.id)
            .onSuccess { repository.replaceResidents(it) }
            .onFailure { errors += "residents: ${remote.mapError(it)}" }

        remote.fetchResidentFaces(store.id)
            .onSuccess { repository.replaceResidentFaces(it) }
            .onFailure { errors += "resident_faces: ${remote.mapError(it)}" }

        remote.fetchEvents(store.id)
            .onSuccess { list ->
                repository.replaceEvents(list)
                _recordingsCount.value = list.size.coerceAtMost(30)
                _storageUsedGb.value = (list.size * 0.45f).coerceAtMost(_totalStorageGb.value)
            }
            .onFailure { errors += "events: ${remote.mapError(it)}" }

        remote.fetchAlertContacts(store.id)
            .onSuccess { contacts ->
                applyAlertContactsToLocalSettings(contacts.filter { it.isActive }.joinToString(", ") { it.email })
            }
            .onFailure { errors += "alert_contacts: ${remote.mapError(it)}" }

        _isSyncing.value = false
        if (errors.isNotEmpty()) {
            _syncError.value = errors.joinToString("\n")
        }

        // Subscribe to Supabase Realtime ONLY on events for this store
        remote.subscribeToEventsRealtime(
            storeId = store.id,
            scope = viewModelScope,
            onEventsChanged = { refreshEvents(store.id) },
            onRealtimeError = { msg -> _syncError.value = msg }
        )

        // Check reachability / auto-reconnect for saved ONVIF/RTSP cameras
        autoReconnectSavedCameras()
    }

    private suspend fun applyAlertContactsToLocalSettings(emailsCsv: String) {
        val current = repository.getAlertSettings()
        val updated = (current ?: AlertSettings(emails = _currentUserEmail.value)).copy(
            emails = emailsCsv
        )
        repository.saveAlertSettings(updated)
    }

    private suspend fun refreshCameras(storeId: Long): String? {
        return remote.fetchCameras(storeId)
            .onSuccess { repository.replaceCameras(it) }
            .exceptionOrNull()
            ?.let { "cameras/camera_secrets: ${remote.mapError(it)}" }
    }

    private suspend fun refreshResidents(storeId: Long): String? {
        return remote.fetchResidents(storeId)
            .onSuccess { repository.replaceResidents(it) }
            .exceptionOrNull()
            ?.let { "residents: ${remote.mapError(it)}" }
    }

    private suspend fun refreshResidentFaces(storeId: Long): String? {
        return remote.fetchResidentFaces(storeId)
            .onSuccess { repository.replaceResidentFaces(it) }
            .exceptionOrNull()
            ?.let { "resident_faces: ${remote.mapError(it)}" }
    }

    private suspend fun refreshEvents(storeId: Long): String? {
        return remote.fetchEvents(storeId)
            .onSuccess { list ->
                repository.replaceEvents(list)
                _recordingsCount.value = list.size.coerceAtMost(30)
                _storageUsedGb.value = (list.size * 0.45f).coerceAtMost(_totalStorageGb.value)
            }
            .exceptionOrNull()
            ?.let { "events: ${remote.mapError(it)}" }
    }

    private suspend fun refreshAlertContacts(storeId: Long): String? {
        return remote.fetchAlertContacts(storeId)
            .onSuccess { contacts ->
                applyAlertContactsToLocalSettings(contacts.filter { it.isActive }.joinToString(", ") { it.email })
            }
            .exceptionOrNull()
            ?.let { "alert_contacts: ${remote.mapError(it)}" }
    }

    // Reload-on-open helpers (skipped in Guest Mode)
    fun reloadDashboardData() {
        val storeId = _activeStore.value?.id ?: return
        if (_isGuestMode.value || storeId <= 0L) return
        viewModelScope.launch {
            _isLoadingDashboard.value = true
            try {
                val errors = listOfNotNull(
                    refreshCameras(storeId),
                    refreshEvents(storeId),
                    refreshResidents(storeId),
                    refreshResidentFaces(storeId)
                )
                _syncError.value = if (errors.isEmpty()) null else errors.joinToString("\n")
            } finally {
                _isLoadingDashboard.value = false
            }
        }
    }

    fun reloadCameras() {
        val storeId = _activeStore.value?.id ?: return
        if (_isGuestMode.value || storeId <= 0L) return
        viewModelScope.launch {
            _isLoadingCameras.value = true
            try {
                val err = refreshCameras(storeId)
                if (err != null) _syncError.value = err else _syncError.value = null
            } finally {
                _isLoadingCameras.value = false
            }
        }
    }

    fun reloadResidents() {
        val storeId = _activeStore.value?.id ?: return
        if (_isGuestMode.value || storeId <= 0L) return
        viewModelScope.launch {
            _isLoadingResidents.value = true
            try {
                val errors = listOfNotNull(
                    refreshResidents(storeId),
                    refreshResidentFaces(storeId)
                )
                if (errors.isNotEmpty()) {
                    val msg = errors.joinToString("\n")
                    _syncError.value = msg
                    _residentError.value = msg
                } else {
                    _syncError.value = null
                }
            } finally {
                _isLoadingResidents.value = false
            }
        }
    }

    fun reloadEvents() {
        val storeId = _activeStore.value?.id ?: return
        if (_isGuestMode.value || storeId <= 0L) return
        viewModelScope.launch {
            _isLoadingEvents.value = true
            try {
                val err = refreshEvents(storeId)
                if (err != null) _syncError.value = err else _syncError.value = null
            } finally {
                _isLoadingEvents.value = false
            }
        }
    }

    fun reloadAlertContacts() {
        val storeId = _activeStore.value?.id ?: return
        if (_isGuestMode.value || storeId <= 0L) return
        viewModelScope.launch {
            val err = refreshAlertContacts(storeId)
            if (err != null) _syncError.value = err else _syncError.value = null
        }
    }

    // =========================================================================
    // Residents (Moradores): 3 to 5 photos -> SFace 128-dim embeddings -> Supabase
    // =========================================================================
    fun saveResident(name: String, photoUris: List<Uri>, onSuccess: () -> Unit) {
        _residentError.value = null
        _residentNotice.value = null

        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            _residentError.value = "Introduza o nome do morador."
            return
        }
        if (photoUris.size !in 3..5) {
            _residentError.value = "Selecione entre 3 e 5 fotos com a cara visível."
            return
        }
        val storeId = _activeStore.value?.id
        if (storeId == null) {
            _residentError.value = "Loja não carregada. Verifique a ligação à internet."
            return
        }

        viewModelScope.launch {
            _isSavingResident.value = true
            try {
                val modelsResult = OpenCvModelManager.ensureModelsReady(getApplication())
                if (modelsResult.isFailure) {
                    _residentError.value = modelsResult.exceptionOrNull()?.message
                        ?: "Os modelos faciais (YuNet/SFace) ainda não estão prontos."
                    return@launch
                }

                // Extract 128-dim SFace embedding from each photo off the main thread
                val extracted = withContext(Dispatchers.Default) {
                    val items = mutableListOf<Pair<ByteArray, FloatArray>>()
                    for ((index, uri) in photoUris.withIndex()) {
                        val bitmap = OpenCvFaceEngine.decodeBitmapFromUri(getApplication(), uri)
                            ?: return@withContext Result.failure<List<Pair<ByteArray, FloatArray>>>(
                                Exception("Não foi possível abrir a foto ${index + 1}.")
                            )
                        val embedding = OpenCvFaceEngine.extractPrimaryFaceEmbedding(getApplication(), bitmap)
                        val jpeg = OpenCvFaceEngine.compressJpeg(bitmap, quality = 85)
                        if (!bitmap.isRecycled) bitmap.recycle()

                        if (embedding == null || embedding.size != OpenCvFaceEngine.EMBEDDING_SIZE) {
                            return@withContext Result.failure(
                                Exception("Não foi detetada nenhuma cara nítida na foto ${index + 1}. Escolha outra foto de frente.")
                            )
                        }
                        items += jpeg to embedding
                    }
                    Result.success(items)
                }

                val facesData = extracted.getOrElse { err ->
                    _residentError.value = err.message ?: "Falha ao analisar as fotos."
                    return@launch
                }

                if (_isGuestMode.value) {
                    val residentId = repository.insertResident(
                        Resident(storeId = storeId, name = cleanName)
                    )
                    val dir = File(getApplication<Application>().filesDir, "resident_faces").apply { mkdirs() }
                    for ((idx, pair) in facesData.withIndex()) {
                        val file = File(dir, "res_${residentId}_${System.currentTimeMillis()}_$idx.jpg")
                        file.writeBytes(pair.first)
                        repository.insertResidentFace(
                            ResidentFace(
                                storeId = storeId,
                                residentId = residentId,
                                imagePath = file.absolutePath,
                                embeddingCsv = ResidentFace.encodeEmbedding(pair.second)
                            )
                        )
                    }
                    _residentNotice.value = "Morador '$cleanName' guardado localmente com ${facesData.size} fotos."
                    onSuccess()
                    return@launch
                }

                // Remote Supabase persistence: residents + faces bucket (<store_id>/file.jpg) + resident_faces
                val createdResident = remote.insertResident(storeId, cleanName)
                    .getOrElse { err ->
                        _residentError.value = remote.mapError(err)
                        return@launch
                    }
                repository.insertResident(createdResident)

                val uploadedPaths = mutableListOf<String>()
                var failedMessage: String? = null

                for ((idx, pair) in facesData.withIndex()) {
                    val fileName = "resident_${createdResident.id}_${System.currentTimeMillis()}_$idx.jpg"
                    val uploadRes = remote.uploadFaceImage(storeId, fileName, pair.first)
                    if (uploadRes.isFailure) {
                        failedMessage = remote.mapError(uploadRes.exceptionOrNull())
                        break
                    }
                    val storagePath = uploadRes.getOrThrow()
                    uploadedPaths += storagePath

                    val faceRes = remote.insertResidentFace(
                        storeId = storeId,
                        residentId = createdResident.id,
                        imagePath = storagePath,
                        embedding = pair.second
                    )
                    if (faceRes.isFailure) {
                        failedMessage = remote.mapError(faceRes.exceptionOrNull())
                        break
                    }
                    repository.insertResidentFace(faceRes.getOrThrow())
                }

                if (failedMessage != null) {
                    // Clean up partial resident so DB stays consistent
                    remote.deleteFaceImages(uploadedPaths)
                    remote.deleteResident(createdResident.id, storeId)
                    repository.deleteFacesForResident(createdResident.id)
                    repository.deleteResident(createdResident.id)
                    _residentError.value = failedMessage
                    showErrorToast(failedMessage)
                    return@launch
                }

                val reloadErr = listOfNotNull(
                    refreshResidents(storeId),
                    refreshResidentFaces(storeId)
                ).joinToString("\n").ifBlank { null }
                if (reloadErr != null) {
                    _syncError.value = reloadErr
                } else {
                    _syncError.value = null
                }
                _residentNotice.value = "Morador '$cleanName' guardado com ${facesData.size} fotos e embeddings."
                showSuccessToast("Guardado com sucesso")
                onSuccess()
            } finally {
                _isSavingResident.value = false
            }
        }
    }

    fun updateResidentName(resident: Resident, newName: String, onDone: (Boolean) -> Unit = {}) {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) {
            _residentError.value = "O nome do morador não pode ficar vazio."
            onDone(false)
            return
        }
        val storeId = _activeStore.value?.id
        if (storeId == null) {
            _residentError.value = "Loja não carregada. Verifique a ligação à internet."
            onDone(false)
            return
        }

        _residentError.value = null
        _residentNotice.value = null
        viewModelScope.launch {
            if (_isGuestMode.value) {
                repository.insertResident(resident.copy(name = cleanName))
                _residentNotice.value = "Morador atualizado localmente para '$cleanName'."
                onDone(true)
                return@launch
            }
            remote.updateResident(resident.id, storeId, cleanName)
                .onSuccess { updated ->
                    repository.insertResident(updated)
                    val reloadErr = refreshResidents(storeId)
                    if (reloadErr != null) _syncError.value = reloadErr else _syncError.value = null
                    _residentNotice.value = "Morador atualizado para '$cleanName'."
                    showSuccessToast("Guardado com sucesso")
                    onDone(true)
                }
                .onFailure { err ->
                    val msg = remote.mapError(err)
                    _residentError.value = msg
                    _syncError.value = msg
                    showErrorToast(msg)
                    onDone(false)
                }
        }
    }

    fun deleteResident(resident: Resident) {
        val storeId = _activeStore.value?.id ?: return
        viewModelScope.launch {
            val faces = repository.getFacesForResident(resident.id)
            if (_isGuestMode.value) {
                faces.forEach { face ->
                    runCatching {
                        val f = File(face.imagePath)
                        if (f.exists()) f.delete()
                    }
                }
                repository.deleteFacesForResident(resident.id)
                repository.deleteResident(resident.id)
                return@launch
            }

            val remotePaths = faces.map { it.imagePath }.filter { it.contains("/") && !it.startsWith("/") }
            remote.deleteResident(resident.id, storeId)
                .onSuccess {
                    if (remotePaths.isNotEmpty()) {
                        remote.deleteFaceImages(remotePaths)
                            .onFailure { _residentError.value = remote.mapError(it) }
                        remotePaths.forEach { signedFaceUrlCache.remove(it) }
                    }
                    repository.deleteFacesForResident(resident.id)
                    repository.deleteResident(resident.id)
                    val reloadErr = listOfNotNull(
                        refreshResidents(storeId),
                        refreshResidentFaces(storeId)
                    ).joinToString("\n").ifBlank { null }
                    _syncError.value = reloadErr
                    showSuccessToast("Apagado com sucesso")
                }
                .onFailure {
                    val msg = remote.mapError(it)
                    _residentError.value = msg
                    _syncError.value = msg
                    showErrorToast(msg)
                }
        }
    }

    suspend fun resolveResidentFaceModel(imagePath: String): Any? {
        if (imagePath.isBlank()) return null
        val localFile = File(imagePath)
        if (imagePath.startsWith("/") && localFile.exists()) return localFile
        signedFaceUrlCache[imagePath]?.let { return it }
        if (_isGuestMode.value) return null
        val signed = remote.createSignedFaceUrl(imagePath).getOrNull() ?: return null
        signedFaceUrlCache[imagePath] = signed
        return signed
    }

    fun onUnknownFaceAlertTriggered(
        cameraName: String,
        siteName: String,
        bestSimilarity: Float
    ) {
        AlertSoundPlayer.playAlertSound(getApplication())
        val confidencePct = ((1f - bestSimilarity).coerceIn(0f, 1f) * 100f)
        _activeForbiddenAlert.value = ForbiddenAlert(
            personName = "Cara Desconhecida",
            personRole = "A gravar clip de 30s sem áudio...",
            personImagePath = "",
            cameraName = cameraName,
            siteName = siteName,
            confidence = confidencePct,
            timestamp = System.currentTimeMillis()
        )
    }

    suspend fun uploadUnknownFaceVideoAndRecordEvent(
        cameraId: Long,
        cameraName: String,
        siteName: String,
        bestSimilarity: Float,
        videoFile: File
    ): Result<String> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
        val confidencePct = ((1f - bestSimilarity).coerceIn(0f, 1f) * 100f)
        val storeId = _activeStore.value?.id

        if (_isGuestMode.value || storeId == null || storeId <= 0L) {
            val localDir = File(getApplication<Application>().filesDir, "unknown_videos").apply { mkdirs() }
            val dest = File(localDir, videoFile.name)
            runCatching {
                videoFile.copyTo(dest, overwrite = true)
                videoFile.delete()
            }
            val event = Event(
                cameraId = cameraId,
                cameraName = cameraName,
                zoneName = siteName,
                type = "CARA DESCONHECIDA",
                badgeType = "DESCONHECIDO",
                confidence = confidencePct,
                timestamp = now,
                timeLabel = timeLabel,
                imageResId = "suspect",
                videoPath = dest.absolutePath,
                isAThreat = true,
                isSynced = false
            )
            repository.insertEvent(event)
            return@withContext Result.success("Vídeo guardado localmente (modo visitante).")
        }

        val uploadResult = remote.uploadUnknownFaceVideo(storeId, videoFile.name, videoFile)
        val remoteVideoPath = uploadResult.getOrElse { err ->
            val msg = remote.mapError(err)
            _syncError.value = msg
            // Still record the event locally so nothing is lost
            repository.insertEvent(
                Event(
                    cameraId = cameraId,
                    cameraName = cameraName,
                    zoneName = siteName,
                    type = "CARA DESCONHECIDA",
                    badgeType = "DESCONHECIDO",
                    confidence = confidencePct,
                    timestamp = now,
                    timeLabel = timeLabel,
                    imageResId = "suspect",
                    videoPath = videoFile.absolutePath,
                    isAThreat = true,
                    isSynced = false
                )
            )
            return@withContext Result.failure(Exception(msg, err))
        }

        val event = Event(
            cameraId = cameraId,
            cameraName = cameraName,
            zoneName = siteName,
            type = "CARA DESCONHECIDA",
            badgeType = "DESCONHECIDO",
            confidence = confidencePct,
            timestamp = now,
            timeLabel = timeLabel,
            imageResId = "suspect",
            videoPath = remoteVideoPath,
            isAThreat = true,
            isSynced = true
        )

        val insertResult = remote.insertEvent(event, storeId)
        runCatching { videoFile.delete() }

        insertResult.onSuccess { saved ->
            repository.insertEvent(saved)
            val reloadErr = refreshEvents(storeId)
            _syncError.value = reloadErr
            return@withContext Result.success("Evento registado com vídeo: $remoteVideoPath")
        }.onFailure { err ->
            val msg = remote.mapError(err)
            _syncError.value = msg
            repository.insertEvent(event.copy(isSynced = false))
            return@withContext Result.failure(Exception(msg, err))
        }

        Result.failure(Exception("Falha ao registar evento."))
    }

    // =========================================================================
    // Real ONVIF WS-Discovery scan on local Wi-Fi (never fakes cameras)
    // =========================================================================
    fun startWifiCameraScan() {
        if (_isScanningWifi.value) return
        _isScanningWifi.value = true
        _hasCompletedWifiScan.value = false
        _discoveredWifiCameras.value = emptyList()

        viewModelScope.launch {
            val found = OnvifDiscoveryClient.discover(getApplication())
                .map { device ->
                    DiscoveredCamera(
                        name = device.name,
                        ip = device.ip,
                        port = device.port,
                        protocol = device.protocol,
                        xAddr = device.xAddr
                    )
                }
            _discoveredWifiCameras.value = found
            _isScanningWifi.value = false
            _hasCompletedWifiScan.value = true
        }
    }

    fun toggleAutoConnect(enabled: Boolean) {
        _isAutoConnectEnabled.value = enabled
        if (enabled) {
            viewModelScope.launch { autoReconnectSavedCameras() }
        }
    }

    fun hasEncryptedCredentials(cameraId: Long): Boolean {
        return credentialStore.hasCredentials(cameraId)
    }

    // ONVIF onboarding: never guesses passwords; asks user only if camera returns 401/NotAuthorized
    fun startOnvifOnboarding(camera: DiscoveredCamera) {
        pendingOnvifCamera = camera
        pendingOnvifUsername = null
        pendingOnvifPassword = null
        pendingOnvifRtspUrl = null
        pendingOnvifUsedAuth = false
        probePendingOnvifCamera(username = null, password = null)
    }

    fun submitOnvifCredentials(username: String, password: String) {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty()) return
        pendingOnvifUsername = cleanUser
        pendingOnvifPassword = password
        probePendingOnvifCamera(username = cleanUser, password = password)
    }

    fun retryOnvifOnboarding() {
        probePendingOnvifCamera(pendingOnvifUsername, pendingOnvifPassword)
    }

    fun dismissOnvifOnboarding() {
        _onvifOnboardingState.value = OnvifOnboardingState.Idle
        pendingOnvifCamera = null
        pendingOnvifUsername = null
        pendingOnvifPassword = null
        pendingOnvifRtspUrl = null
        pendingOnvifUsedAuth = false
    }

    private fun probePendingOnvifCamera(username: String?, password: String?) {
        val cam = pendingOnvifCamera ?: return
        _onvifOnboardingState.value = OnvifOnboardingState.Probing(cam)

        viewModelScope.launch {
            val result = OnvifClient.probeAndGetRtspUri(
                xAddr = cam.xAddr,
                fallbackHost = cam.ip,
                fallbackPort = cam.port,
                username = username,
                password = password
            )
            when (result) {
                is OnvifConnectResult.Success -> {
                    pendingOnvifRtspUrl = result.rtspUrl
                    pendingOnvifUsedAuth = result.usedAuth
                    val displayName = result.deviceName.ifBlank { cam.name }
                    _onvifOnboardingState.value = OnvifOnboardingState.ReadyToSave(
                        camera = cam,
                        suggestedName = displayName,
                        rtspUrl = result.rtspUrl,
                        usedAuth = result.usedAuth
                    )
                }
                is OnvifConnectResult.AuthRequired -> {
                    _onvifOnboardingState.value = OnvifOnboardingState.AuthRequired(
                        camera = cam,
                        message = result.message
                    )
                }
                is OnvifConnectResult.Error -> {
                    _onvifOnboardingState.value = OnvifOnboardingState.Error(
                        camera = cam,
                        message = result.message
                    )
                }
            }
        }
    }

    fun saveOnvifCamera(name: String, siteName: String) {
        val cam = pendingOnvifCamera ?: return
        val rtsp = pendingOnvifRtspUrl ?: return
        val user = pendingOnvifUsername
        val pass = pendingOnvifPassword
        val usedAuth = pendingOnvifUsedAuth
        val storeId = _activeStore.value?.id

        if (storeId == null) {
            _syncError.value = "Loja não carregada. Verifique a ligação à internet."
            return
        }

        viewModelScope.launch {
            val existing = repository.allCameras.firstOrNull()
                ?.firstOrNull { !it.isPhoneCamera && it.ipAddress == cam.ip }

            val candidate = if (existing != null) {
                existing.copy(
                    name = name,
                    location = siteName.ifBlank { existing.location },
                    siteName = siteName,
                    rtspUrl = rtsp,
                    port = cam.port,
                    protocol = "ONVIF",
                    onvifXAddr = cam.xAddr,
                    requiresAuth = usedAuth,
                    username = "",
                    password = "",
                    isOnline = true,
                    isAutoReconnect = true
                )
            } else {
                Camera(
                    storeId = storeId,
                    name = name,
                    location = siteName.ifBlank { "Rede Wi-Fi Local" },
                    siteName = siteName,
                    ipAddress = cam.ip,
                    rtspUrl = rtsp,
                    port = cam.port,
                    protocol = "ONVIF",
                    username = "",
                    password = "",
                    isOnline = true,
                    onvifXAddr = cam.xAddr,
                    requiresAuth = usedAuth,
                    isAutoReconnect = true
                )
            }

            if (_isGuestMode.value) {
                val savedId = if (existing != null) {
                    repository.updateCamera(candidate)
                    existing.id
                } else {
                    repository.insertCamera(candidate)
                }
                if (usedAuth && !user.isNullOrBlank() && pass != null) {
                    credentialStore.saveCredentials(savedId, user, pass)
                }
                _syncError.value = null
                dismissOnvifOnboarding()
                return@launch
            }

            val remoteResult = if (existing != null) {
                remote.updateCamera(candidate, storeId)
            } else {
                remote.insertCamera(candidate, storeId)
            }

            remoteResult.onSuccess { saved ->
                repository.insertCamera(saved)
                if (usedAuth && !user.isNullOrBlank() && pass != null) {
                    credentialStore.saveCredentials(saved.id, user, pass)
                }
                val reloadErr = refreshCameras(storeId)
                _syncError.value = reloadErr
                showSuccessToast("Guardado com sucesso")
                dismissOnvifOnboarding()
            }.onFailure { error ->
                val msg = remote.mapError(error)
                _syncError.value = msg
                _onvifOnboardingState.value = OnvifOnboardingState.Error(cam, msg)
                showErrorToast(msg)
            }
        }
    }

    // Automatically reconnect saved cameras on startup using local encrypted credentials
    private suspend fun autoReconnectSavedCameras() {
        val saved = repository.allCameras.firstOrNull() ?: return
        if (!_isAutoConnectEnabled.value) return

        for (cam in saved) {
            if (cam.isPhoneCamera || !cam.isAutoReconnect) continue
            reconnectCameraInternal(cam)
        }
    }

    fun reconnectCamera(camera: Camera) {
        if (camera.isPhoneCamera) return
        viewModelScope.launch {
            reconnectCameraInternal(camera)
        }
    }

    private suspend fun reconnectCameraInternal(camera: Camera) {
        val creds = credentialStore.getCredentials(camera.id)
        val updated = if (camera.protocol.equals("ONVIF", ignoreCase = true) && camera.onvifXAddr.isNotBlank()) {
            when (
                val result = OnvifClient.probeAndGetRtspUri(
                    xAddr = camera.onvifXAddr,
                    fallbackHost = camera.ipAddress,
                    fallbackPort = camera.port,
                    username = creds?.username,
                    password = creds?.password
                )
            ) {
                is OnvifConnectResult.Success -> camera.copy(
                    isOnline = true,
                    rtspUrl = result.rtspUrl,
                    timestamp = System.currentTimeMillis()
                )
                is OnvifConnectResult.AuthRequired -> camera.copy(isOnline = false, requiresAuth = true)
                is OnvifConnectResult.Error -> {
                    val hostPort = OnvifClient.extractHostAndPort(camera.rtspUrl, camera.port)
                    val reachable = hostPort != null && OnvifClient.testTcpReachability(hostPort.first, hostPort.second)
                    camera.copy(isOnline = reachable)
                }
            }
        } else {
            val hostPort = OnvifClient.extractHostAndPort(camera.rtspUrl.ifBlank { camera.ipAddress }, camera.port)
            val reachable = hostPort != null && OnvifClient.testTcpReachability(hostPort.first, hostPort.second)
            camera.copy(isOnline = reachable)
        }

        if (updated != camera) {
            repository.updateCamera(updated)
            if (!_isGuestMode.value) {
                _activeStore.value?.id?.let { storeId ->
                    remote.updateCamera(updated, storeId)
                        .onFailure { _syncError.value = remote.mapError(it) }
                }
            }
        }
    }

    fun toggleTelescale(enabled: Boolean) {
        _isTelescaleEnabled.value = enabled
        _telescaleStatus.value = if (enabled) "Sempre On (Conectado)" else "Desconectado"
    }

    fun updateTelescaleConfig(ip: String, authKey: String) {
        _telescaleIp.value = ip
        _telescaleAuthKey.value = authKey
    }

    // Real TCP reachability test for manual camera entry
    fun testCameraConnection(ip: String, rtspUrl: String, port: Int) {
        viewModelScope.launch {
            _testConnectionState.value = TestState.Testing
            val candidate = if (ip.contains("://")) ip else rtspUrl.ifBlank { ip }
            if (!OnvifClient.isValidRtspOrHost(candidate)) {
                _testConnectionState.value = TestState.Error("Endereço inválido. Use IP ou URL rtsp:// válido.")
                return@launch
            }
            val hostPort = OnvifClient.extractHostAndPort(candidate, port)
            if (hostPort == null) {
                _testConnectionState.value = TestState.Error("Não foi possível interpretar o endereço ou porta.")
                return@launch
            }
            val reachable = OnvifClient.testTcpReachability(hostPort.first, hostPort.second)
            if (reachable) {
                _testConnectionState.value = TestState.Success("Dispositivo acessível em ${hostPort.first}:${hostPort.second}.")
            } else {
                _testConnectionState.value = TestState.Error("Sem resposta em ${hostPort.first}:${hostPort.second}. Verifique a rede Wi-Fi e a porta.")
            }
        }
    }

    fun resetTestConnectionState() {
        _testConnectionState.value = TestState.Idle
    }

    // =========================================================================
    // Camera CRUD (Supabase Postgrest + local Room mirror + encrypted local creds)
    // =========================================================================
    fun addCamera(
        name: String,
        location: String,
        ip: String,
        rtsp: String,
        port: Int,
        protocol: String,
        user: String,
        pass: String,
        siteName: String = "",
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        val storeId = _activeStore.value?.id
        if (storeId == null) {
            val msg = "Sem ligação à loja no Supabase. Verifique a internet."
            _syncError.value = msg
            onResult(false, msg)
            return
        }

        viewModelScope.launch {
            _isSavingCamera.value = true
            try {
                val cleanIp = ip.trim()
                val rtspFinal = when {
                    rtsp.isNotBlank() && rtsp.contains("://") -> rtsp.trim()
                    cleanIp.contains("://") -> cleanIp
                    else -> "rtsp://$cleanIp:$port/live"
                }
                val parsedHost = OnvifClient.extractHostAndPort(cleanIp, port)?.first ?: cleanIp
                val hasCreds = user.isNotBlank() && pass.isNotEmpty()
                val candidate = Camera(
                    storeId = storeId,
                    name = name.trim(),
                    location = location.trim().ifBlank { siteName },
                    siteName = siteName.trim(),
                    ipAddress = parsedHost,
                    rtspUrl = rtspFinal,
                    port = port,
                    protocol = protocol,
                    username = "",
                    password = "",
                    isOnline = true,
                    requiresAuth = hasCreds,
                    isAutoReconnect = true
                )

                if (_isGuestMode.value) {
                    val savedId = repository.insertCamera(candidate)
                    if (hasCreds) {
                        credentialStore.saveCredentials(savedId, user.trim(), pass)
                    }
                    _syncError.value = null
                    onResult(true, null)
                    return@launch
                }

                remote.insertCamera(candidate, storeId)
                    .onSuccess { saved ->
                        repository.insertCamera(saved)
                        if (hasCreds) {
                            credentialStore.saveCredentials(saved.id, user.trim(), pass)
                        }
                        val reloadErr = refreshCameras(storeId)
                        _syncError.value = reloadErr
                        showSuccessToast("Guardado com sucesso")
                        onResult(true, null)
                    }
                    .onFailure {
                        val msg = remote.mapError(it)
                        _syncError.value = msg
                        showErrorToast(msg)
                        onResult(false, msg)
                    }
            } finally {
                _isSavingCamera.value = false
            }
        }
    }

    fun savePhoneCamera(siteName: String) {
        val storeId = _activeStore.value?.id
        if (storeId == null) {
            _syncError.value = "Sem ligação à loja no Supabase. Verifique a internet."
            return
        }

        viewModelScope.launch {
            val existing = repository.allCameras.firstOrNull()?.firstOrNull { it.isPhoneCamera }
            if (_isGuestMode.value) {
                if (existing != null) {
                    repository.updateCamera(
                        existing.copy(
                            siteName = siteName,
                            location = siteName.ifBlank { "Telefone Local" },
                            isOnline = true,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                } else {
                    repository.insertCamera(
                        Camera(
                            storeId = storeId,
                            name = "Câmara do Telefone",
                            location = siteName.ifBlank { "Telefone Local" },
                            siteName = siteName,
                            ipAddress = "local",
                            rtspUrl = "phone://local",
                            port = 0,
                            protocol = "TELEFONE",
                            isOnline = true,
                            isPhoneCamera = true,
                            isAutoReconnect = false
                        )
                    )
                }
                _syncError.value = null
                return@launch
            }

            val result = if (existing != null) {
                remote.updateCamera(
                    existing.copy(
                        siteName = siteName,
                        location = siteName.ifBlank { "Telefone Local" },
                        isOnline = true,
                        timestamp = System.currentTimeMillis()
                    ),
                    storeId
                )
            } else {
                remote.insertCamera(
                    Camera(
                        storeId = storeId,
                        name = "Câmara do Telefone",
                        location = siteName.ifBlank { "Telefone Local" },
                        siteName = siteName,
                        ipAddress = "local",
                        rtspUrl = "phone://local",
                        port = 0,
                        protocol = "TELEFONE",
                        isOnline = true,
                        isPhoneCamera = true,
                        isAutoReconnect = false
                    ),
                    storeId
                )
            }

            result.onSuccess { saved ->
                repository.insertCamera(saved)
                val reloadErr = refreshCameras(storeId)
                _syncError.value = reloadErr
                showSuccessToast("Guardado com sucesso")
            }.onFailure {
                val msg = remote.mapError(it)
                _syncError.value = msg
                showErrorToast(msg)
            }
        }
    }

    fun updateCameraSiteAndReconnect(camera: Camera, siteName: String, autoReconnect: Boolean) {
        val storeId = _activeStore.value?.id ?: return
        val updated = camera.copy(
            siteName = siteName.trim(),
            location = siteName.trim().ifBlank { camera.location },
            isAutoReconnect = autoReconnect
        )
        viewModelScope.launch {
            if (_isGuestMode.value) {
                repository.updateCamera(updated)
                _syncError.value = null
                return@launch
            }
            remote.updateCamera(updated, storeId)
                .onSuccess { saved ->
                    repository.updateCamera(saved)
                    val reloadErr = refreshCameras(storeId)
                    _syncError.value = reloadErr
                    showSuccessToast("Guardado com sucesso")
                }
                .onFailure {
                    val msg = remote.mapError(it)
                    _syncError.value = msg
                    showErrorToast(msg)
                }
        }
    }

    fun selectCamera(cameraId: Long?) {
        _selectedCameraId.value = cameraId
    }

    fun deleteCamera(cameraId: Long) {
        val storeId = _activeStore.value?.id ?: return
        viewModelScope.launch {
            if (_isGuestMode.value) {
                credentialStore.deleteCredentials(cameraId)
                repository.deleteCamera(cameraId)
                _syncError.value = null
                return@launch
            }
            remote.deleteCamera(cameraId, storeId)
                .onSuccess {
                    credentialStore.deleteCredentials(cameraId)
                    repository.deleteCamera(cameraId)
                    val reloadErr = refreshCameras(storeId)
                    _syncError.value = reloadErr
                    showSuccessToast("Apagado com sucesso")
                }
                .onFailure {
                    val msg = remote.mapError(it)
                    _syncError.value = msg
                    showErrorToast(msg)
                }
        }
    }

    // =========================================================================
    // Person Registration & Forbidden Site Alerting
    // =========================================================================
    fun savePerson(
        existing: Person?,
        name: String,
        role: String,
        forbiddenSites: List<String>,
        pickedImageUri: Uri?,
        capturedBitmap: Bitmap?
    ) {
        val storeId = _activeStore.value?.id
        if (storeId == null) {
            _syncError.value = "Sem ligação à loja no Supabase. Verifique a internet."
            return
        }

        viewModelScope.launch {
            var facePath = existing?.faceImagePath.orEmpty()
            var descriptor = existing?.faceDescriptor.orEmpty()

            val savedFace = when {
                capturedBitmap != null -> LocalFaceMatcher.saveFaceBitmap(getApplication(), capturedBitmap)
                pickedImageUri != null -> LocalFaceMatcher.saveFaceFromUri(getApplication(), pickedImageUri)
                else -> null
            }

            if (savedFace != null) {
                if (existing != null && existing.faceImagePath.isNotBlank() && existing.faceImagePath != savedFace.filePath) {
                    LocalFaceMatcher.deleteFaceFileIfOwned(getApplication(), existing.faceImagePath)
                }
                facePath = savedFace.filePath
                descriptor = savedFace.descriptor
            }

            val encodedSites = SiteOptions.encodeSites(forbiddenSites)
            // Note: 'persons' table is not part of the existing Supabase schema, so Sítios Proibidos stay local in Room.
            if (existing == null) {
                repository.insertPerson(
                    Person(
                        name = name,
                        role = role,
                        faceImagePath = facePath,
                        faceDescriptor = descriptor,
                        forbiddenSites = encodedSites
                    )
                )
            } else {
                repository.updatePerson(
                    existing.copy(
                        name = name,
                        role = role,
                        faceImagePath = facePath,
                        faceDescriptor = descriptor,
                        forbiddenSites = encodedSites
                    )
                )
            }
            _syncError.value = null
        }
    }

    fun deletePerson(person: Person) {
        viewModelScope.launch {
            LocalFaceMatcher.deleteFaceFileIfOwned(getApplication(), person.faceImagePath)
            repository.deletePerson(person.id)
            _syncError.value = null
        }
    }

    fun onForbiddenPersonRecognized(
        person: Person,
        cameraName: String,
        cameraId: Long,
        siteName: String,
        confidence: Float
    ) {
        if (!person.isForbiddenAt(siteName)) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
            val imageRef = if (person.faceImagePath.isNotBlank()) "file:${person.faceImagePath}" else "suspect"

            val event = Event(
                cameraId = cameraId,
                cameraName = cameraName,
                zoneName = siteName,
                type = "ACESSO PROIBIDO: ${person.name}",
                badgeType = "ACESSO PROIBIDO",
                confidence = confidence,
                timestamp = now,
                timeLabel = timeLabel,
                imageResId = imageRef,
                videoPath = "/recordings/local/alert_${now}.mp4",
                isAThreat = true
            )

            // Always show the screen alert and play sound immediately for safety
            _activeForbiddenAlert.value = ForbiddenAlert(
                personName = person.name,
                personRole = person.role,
                personImagePath = person.faceImagePath,
                cameraName = cameraName,
                siteName = siteName,
                confidence = confidence,
                timestamp = now
            )
            AlertSoundPlayer.playAlertSound(getApplication())

            // Persist to Supabase (or local Room only when in guest mode)
            val storeId = _activeStore.value?.id
            if (!_isGuestMode.value && storeId != null) {
                remote.insertEvent(event, storeId)
                    .onSuccess { saved ->
                        repository.insertEvent(saved)
                        val reloadErr = refreshEvents(storeId)
                        _syncError.value = reloadErr
                    }
                    .onFailure { error ->
                        repository.insertEvent(event.copy(isSynced = false))
                        _syncError.value = remote.mapError(error)
                    }

                val matchedCam = cameras.value.find { it.id == cameraId }
                if (matchedCam != null) {
                    val alerted = matchedCam.copy(
                        hasActiveAlert = true,
                        alertType = "ACESSO PROIBIDO: ${person.name}"
                    )
                    repository.updateCamera(alerted)
                    remote.updateCamera(alerted, storeId)
                        .onFailure { _syncError.value = remote.mapError(it) }
                }
            } else {
                repository.insertEvent(event.copy(isSynced = false))
                val matchedCam = cameras.value.find { it.id == cameraId }
                if (matchedCam != null) {
                    repository.updateCamera(
                        matchedCam.copy(
                            hasActiveAlert = true,
                            alertType = "ACESSO PROIBIDO: ${person.name}"
                        )
                    )
                }
            }
        }
    }

    fun triggerPersonForbiddenAlertTest(person: Person) {
        val forbiddenSite = person.forbiddenSitesList().firstOrNull() ?: return
        val matchedCam = cameras.value.firstOrNull { it.siteName.equals(forbiddenSite, ignoreCase = true) }
        onForbiddenPersonRecognized(
            person = person,
            cameraName = matchedCam?.name ?: "Câmara ($forbiddenSite)",
            cameraId = matchedCam?.id ?: 0L,
            siteName = forbiddenSite,
            confidence = 96.4f
        )
    }

    fun dismissForbiddenAlert() {
        _activeForbiddenAlert.value = null
    }

    // =========================================================================
    // Alert Settings, Camera Alerts, Zones & Events
    // =========================================================================
    fun updateAlertSettings(settings: AlertSettings) {
        val storeId = _activeStore.value?.id ?: return
        viewModelScope.launch {
            _isSavingSettings.value = true
            try {
                if (_isGuestMode.value) {
                    repository.saveAlertSettings(settings)
                    _syncError.value = null
                    return@launch
                }
                // Only email contacts exist in Supabase ('alert_contacts'); frequency & toggles stay local in Room.
                remote.saveAlertContactEmails(storeId, settings.emails)
                    .onSuccess { savedContacts ->
                        val syncedEmails = savedContacts.filter { it.isActive }.joinToString(", ") { it.email }
                        repository.saveAlertSettings(settings.copy(emails = syncedEmails))
                        val reloadErr = refreshAlertContacts(storeId)
                        _syncError.value = reloadErr
                        showSuccessToast("Guardado com sucesso")
                    }
                    .onFailure {
                        val msg = remote.mapError(it)
                        _syncError.value = msg
                        showErrorToast(msg)
                    }
            } finally {
                _isSavingSettings.value = false
            }
        }
    }

    fun dismissCameraAlert(cameraId: Long) {
        val storeId = _activeStore.value?.id ?: return
        viewModelScope.launch {
            val camera = cameras.value.find { it.id == cameraId } ?: return@launch
            val cleared = camera.copy(hasActiveAlert = false, alertType = null)
            if (_isGuestMode.value) {
                repository.updateCamera(cleared)
                _syncError.value = null
                return@launch
            }
            remote.updateCamera(cleared, storeId)
                .onSuccess { saved ->
                    repository.updateCamera(saved)
                    val reloadErr = refreshCameras(storeId)
                    _syncError.value = reloadErr
                }
                .onFailure { _syncError.value = remote.mapError(it) }
        }
    }

    // Note: 'zones' table is not part of the existing Supabase schema, so monitoring zones stay local in Room.
    fun addZoneToCamera(cameraId: Long, name: String, type: String, sensitivity: Int) {
        viewModelScope.launch {
            val zone = Zone(
                cameraId = cameraId,
                name = name.trim(),
                type = type.trim(),
                sensitivity = sensitivity,
                relativeX = 0.2f,
                relativeY = 0.2f,
                relativeWidth = 0.6f,
                relativeHeight = 0.6f
            )
            repository.insertZone(zone)
            _syncError.value = null
        }
    }

    fun addZoneToSelectedCamera(name: String, type: String, sensitivity: Int) {
        val cameraId = _selectedCameraId.value ?: return
        addZoneToCamera(cameraId, name, type, sensitivity)
    }

    fun getZonesForCamera(cameraId: Long): Flow<List<Zone>> {
        return repository.getZonesForCamera(cameraId)
    }

    fun deleteZone(zoneId: Long) {
        viewModelScope.launch {
            repository.deleteZone(zoneId)
            _syncError.value = null
        }
    }

    // Manual alert test trigger preserved for existing Dashboard button
    fun triggerDemoEvent() {
        viewModelScope.launch {
            val activeCams = cameras.value
            val storeId = _activeStore.value?.id
            if (activeCams.isEmpty() || storeId == null) {
                _syncError.value = "Adicione primeiro uma câmara para testar alertas."
                return@launch
            }

            val cam = activeCams.find { it.siteName.equals("Stock", ignoreCase = true) } ?: activeCams.first()
            val now = System.currentTimeMillis()
            val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))

            val event = Event(
                cameraId = cam.id,
                cameraName = cam.name,
                zoneName = cam.siteName.ifBlank { "Estações de Alta Densidade" },
                type = "MOVIMENTO SUSPEITO",
                badgeType = "ALERTA CRÍTICO",
                confidence = 99.1f,
                timestamp = now,
                timeLabel = timeLabel,
                imageResId = "suspect",
                videoPath = "/recordings/cam${cam.id}/demo_segment.mp4",
                isAThreat = true
            )

            val updatedCam = cam.copy(hasActiveAlert = true, alertType = "MOVIMENTO SUSPEITO")
            if (_isGuestMode.value) {
                repository.updateCamera(updatedCam)
                val savedId = repository.insertEvent(event.copy(isSynced = false))
                val saved = event.copy(id = savedId, isSynced = false)
                _syncError.value = null
                val currentSettings = alertSettings.value ?: AlertSettings(emails = _currentUserEmail.value)
                if (currentSettings.isEmailAlertEnabled && currentSettings.emails.isNotBlank()) {
                    triggerSimulatedEmailSend(saved, currentSettings.emails)
                }
                return@launch
            }

            remote.updateCamera(updatedCam, storeId)
                .onSuccess { repository.updateCamera(it) }
                .onFailure { _syncError.value = remote.mapError(it) }
            remote.insertEvent(event, storeId)
                .onSuccess { saved ->
                    repository.insertEvent(saved)
                    val reloadErr = refreshEvents(storeId)
                    if (reloadErr != null) _syncError.value = reloadErr
                    val currentSettings = alertSettings.value ?: AlertSettings(emails = _currentUserEmail.value)
                    if (currentSettings.isEmailAlertEnabled && currentSettings.emails.isNotBlank()) {
                        triggerSimulatedEmailSend(saved, currentSettings.emails)
                    }
                }
                .onFailure { _syncError.value = remote.mapError(it) }
        }
    }

    private fun triggerSimulatedEmailSend(event: Event, emails: String) {
        val newEmail = EmailLog(
            recipients = emails,
            subject = "[ALERTA EyeOnYou] ${event.type} detetado na câmera: ${event.cameraName}",
            body = """
                Prezado Administrador,
                
                O EyeOnYou detetou um evento inteligente de alta prioridade na sua loja.
                
                Detalhes do Evento:
                -----------------
                Câmera: ${event.cameraName}
                Zona Sensível: ${event.zoneName}
                Tipo de Alerta: ${event.type}
                Confiança: ${String.format("%.1f", event.confidence)}%
                Data/Hora: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(event.timestamp))}
                
                Atenciosamente,
                Sistema EyeOnYou
            """.trimIndent(),
            timestamp = event.timestamp,
            eventAttachedId = event.id
        )

        _sentEmailAlerts.value = listOf(newEmail) + _sentEmailAlerts.value
    }

    override fun onCleared() {
        super.onCleared()
        viewModelScope.launch {
            remote.unsubscribeRealtime()
        }
    }

    private companion object {
        const val GUEST_STORE_ID = -1L
    }
}

// Support states
data class DiscoveredCamera(
    val name: String,
    val ip: String,
    val port: Int,
    val protocol: String,
    val xAddr: String = ""
)

sealed interface OnvifOnboardingState {
    object Idle : OnvifOnboardingState
    data class Probing(val camera: DiscoveredCamera) : OnvifOnboardingState
    data class AuthRequired(val camera: DiscoveredCamera, val message: String) : OnvifOnboardingState
    data class ReadyToSave(
        val camera: DiscoveredCamera,
        val suggestedName: String,
        val rtspUrl: String,
        val usedAuth: Boolean
    ) : OnvifOnboardingState
    data class Error(val camera: DiscoveredCamera, val message: String) : OnvifOnboardingState
}

data class ForbiddenAlert(
    val personName: String,
    val personRole: String,
    val personImagePath: String,
    val cameraName: String,
    val siteName: String,
    val confidence: Float,
    val timestamp: Long
)

sealed interface TestState {
    object Idle : TestState
    object Testing : TestState
    data class Success(val message: String) : TestState
    data class Error(val message: String) : TestState
}

data class EmailLog(
    val recipients: String,
    val subject: String,
    val body: String,
    val timestamp: Long,
    val eventAttachedId: Long
)
