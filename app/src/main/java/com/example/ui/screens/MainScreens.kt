package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AlertSettings
import com.example.data.model.Camera
import com.example.data.model.Event
import com.example.data.model.SiteOptions
import com.example.data.model.Zone
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.example.ui.components.AnimatedEyeLogo
import com.example.ui.components.AppToastHost
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DashboardSkeleton
import com.example.ui.components.DotMeshBackground
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EventsSkeleton
import com.example.ui.components.EyeButton
import com.example.ui.components.EyeCard
import com.example.ui.components.EyeOutlinedButton
import com.example.ui.components.ListSkeleton
import com.example.ui.components.pressScale
import com.example.ui.theme.*
import com.example.ui.viewmodel.DiscoveredCamera
import com.example.ui.viewmodel.EmailLog
import com.example.ui.viewmodel.SurveillanceViewModel
import com.example.ui.viewmodel.TestState
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun MainAppContainer(viewModel: SurveillanceViewModel) {
    val isLoggedIn by viewModel.isLoggedIn.collectAsStateWithLifecycle()

    if (!isLoggedIn) {
        LoginScreen(viewModel = viewModel)
    } else {
        MainNavigationScaffold(viewModel = viewModel)
    }
}

@Composable
fun LoginScreen(viewModel: SurveillanceViewModel) {
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val authNotice by viewModel.authNotice.collectAsStateWithLifecycle()
    val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Full-screen animated dot-mesh background behind login content
        DotMeshBackground(modifier = Modifier.fillMaxSize())

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 450.dp)
            ) {
                // Animated vector shield logo directly on background (unchanged)
                AnimatedEyeLogo(
                modifier = Modifier
                    .size(124.dp)
                    .testTag("animated_eye_logo")
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "EyeOnYou",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "SISTEMAS DE VIGILÂNCIA AI",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.8.sp,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(28.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Acesso ao Sistema",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.align(Alignment.Start)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Inicie sessão com a sua conta Google para aceder às câmaras, moradores e alertas da sua loja.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Start)
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    if (!viewModel.isSupabaseConfigured) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AppWarningContainer)
                                .border(1.dp, AppWarning.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Configuração pendente: defina SUPABASE_URL e SUPABASE_ANON_KEY no painel Secrets (ou no ficheiro .env).",
                                color = AppWarning,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (authError != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AppAlertContainer)
                                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = authError ?: "",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (authNotice != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AppSuccessContainer)
                                .border(1.dp, AppSuccess.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = authNotice ?: "",
                                color = AppSuccess,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    EyeButton(
                        enabled = !isAuthLoading,
                        isLoading = isAuthLoading,
                        onClick = { viewModel.loginWithGoogle() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("google_login_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Entrar com Google",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Text(
                        text = "Autenticação segura no navegador via Supabase (PKCE).",
                        color = TextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        thickness = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    EyeOutlinedButton(
                        enabled = !isAuthLoading,
                        onClick = { viewModel.enterAsGuest() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("guest_login_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Entrar como visitante",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Text(
                        text = "Modo local: os dados ficam apenas neste dispositivo.",
                        color = TextMuted,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(48.dp))

            val currentTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            Text(
                text = "MAPUTO, MZ  •  $currentTime",
                color = TextSecondary,
                fontSize = 12.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "PROTEÇÃO DE NÍVEL CORPORATIVO",
                color = TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        }
    }
}

@Composable
fun MainNavigationScaffold(viewModel: SurveillanceViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeCameraForVideo by remember { mutableStateOf<Camera?>(null) }
    var activeEventForVideo by remember { mutableStateOf<Event?>(null) }
    val activeForbiddenAlert by viewModel.activeForbiddenAlert.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()
    val isGuestMode by viewModel.isGuestMode.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            0 -> viewModel.reloadDashboardData()
            1 -> viewModel.reloadResidents()
            2 -> viewModel.reloadCameras()
            3 -> viewModel.reloadEvents()
            4 -> viewModel.reloadAlertContacts()
        }
    }

    Scaffold(
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    thickness = 1.dp
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        indicatorColor = AppPrimaryContainer
                    )
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Outlined.GridView, contentDescription = "Painel") },
                        label = { Text("Painel", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Outlined.People, contentDescription = "Pessoas") },
                        label = { Text("Pessoas", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Outlined.Videocam, contentDescription = "Câmeras") },
                        label = { Text("Câmeras", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Outlined.History, contentDescription = "Eventos") },
                        label = { Text("Eventos", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 },
                        icon = { Icon(Icons.Outlined.Settings, contentDescription = "Ajustes") },
                        label = { Text("Ajustes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = navColors
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isGuestMode) {
                Surface(
                    color = AppWarningContainer,
                    border = BorderStroke(1.dp, AppWarning.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonOutline,
                            contentDescription = "Modo visitante",
                            tint = AppWarning,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Modo visitante (dados locais)",
                            color = AppWarning,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { viewModel.logout() },
                            modifier = Modifier.testTag("guest_sign_in_button")
                        ) {
                            Text(
                                "Entrar",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            if (isSyncing) {
                LinearProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = AppSurfaceSubtle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }

            if (syncError != null) {
                Surface(
                    color = AppAlertContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WifiOff,
                            contentDescription = "Sem ligação",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = syncError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = { viewModel.retrySync() },
                            modifier = Modifier.testTag("retry_sync_button")
                        ) {
                            Text(
                                "Tentar",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        IconButton(
                            onClick = { viewModel.clearSyncError() },
                            modifier = Modifier.testTag("dismiss_sync_error_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Fechar aviso",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (selectedTab) {
                    0 -> DashboardScreen(
                        viewModel = viewModel,
                        onPlayCamera = { activeCameraForVideo = it },
                        onPlayEvent = { activeEventForVideo = it },
                        onNavigateToEvents = { selectedTab = 3 }
                    )
                    1 -> PeopleScreen(viewModel = viewModel)
                    2 -> CameraManagerScreen(viewModel = viewModel)
                    3 -> EventHistoryScreen(viewModel = viewModel, onPlayEvent = { activeEventForVideo = it })
                    4 -> SettingsScreen(viewModel = viewModel)
                }

            // Simulated Video Clip Player Dialog for Cameras
            if (activeCameraForVideo != null) {
                SimulatedVideoPlayerDialog(
                    title = activeCameraForVideo!!.name,
                    subTitle = activeCameraForVideo!!.siteName.ifBlank { activeCameraForVideo!!.location },
                    isLive = true,
                    imageResId = if (activeCameraForVideo!!.name == "CAIXA 1") "caixa" else "suspect",
                    onDismiss = { activeCameraForVideo = null }
                )
            }

            // Simulated Video Clip Player Dialog for Events
            if (activeEventForVideo != null) {
                SimulatedVideoPlayerDialog(
                    title = activeEventForVideo!!.cameraName,
                    subTitle = "${activeEventForVideo!!.type} (${String.format("%.1f", activeEventForVideo!!.confidence)}%)",
                    isLive = false,
                    imageResId = activeEventForVideo!!.imageResId,
                    onDismiss = { activeEventForVideo = null }
                )
            }

            // Global on-screen alert when a forbidden person is recognized
            activeForbiddenAlert?.let { alert ->
                ForbiddenPersonAlertDialog(
                    alert = alert,
                    onDismiss = { viewModel.dismissForbiddenAlert() },
                    onViewHistory = {
                        viewModel.dismissForbiddenAlert()
                        selectedTab = 3
                    }
                )
            }

            // Bottom toast banner (shown only after Supabase confirmation or error; auto-dismisses in 3s)
            AppToastHost(
                toast = toastMessage,
                onDismiss = { viewModel.clearToast() },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
            }
        }
    }
}

@Composable
fun DashboardScreen(
    viewModel: SurveillanceViewModel,
    onPlayCamera: (Camera) -> Unit,
    onPlayEvent: (Event) -> Unit,
    onNavigateToEvents: () -> Unit
) {
    val cameras by viewModel.cameras.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val activeStore by viewModel.activeStore.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isLoadingDashboard by viewModel.isLoadingDashboard.collectAsStateWithLifecycle()

    val onlineCams = cameras.count { it.isOnline }
    val activeAlertCount = cameras.count { it.hasActiveAlert }

    var showQuickToast by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Dashboard Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "EyeOnYou",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = activeStore?.name ?: "Loja Principal",
                        fontSize = 14.sp,
                        color = CyberCyan
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(CyberSurface)
                        .clickable { showQuickToast = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Notifications",
                        tint = TextPrimary
                    )
                    if (activeAlertCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(ThreatRed)
                                .align(Alignment.TopEnd)
                        )
                    }
                }
            }
        }

        if ((isSyncing || isLoadingDashboard) && cameras.isEmpty() && events.isEmpty()) {
            item {
                DashboardSkeleton()
            }
        } else {
        // Global Stats Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EyeCard(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AppSurfaceSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Wifi, contentDescription = null, tint = SecurityGreen)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("ESTADO GLOBAL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                            Text("$onlineCams Câmeras Online", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = CyberSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    border = BorderStroke(1.dp, if (activeAlertCount > 0) ThreatRed else CyberBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (activeAlertCount > 0) AppAlertContainer else AppSurfaceSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Warning,
                                contentDescription = null,
                                tint = if (activeAlertCount > 0) ThreatRed else TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("ALERTAS RECENTES", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                            Text(
                                text = if (activeAlertCount > 0) "$activeAlertCount Alerta Ativo" else "Nenhum Alerta",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeAlertCount > 0) ThreatRed else TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Live Camera Feeds (Only shown if connected to a live camera)
        val onlineCameras = cameras.filter { it.isOnline }
        if (onlineCameras.isNotEmpty()) {
            // Live Camera Feeds Grid Title
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Monitores em Tempo Real",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    Button(
                        onClick = { viewModel.triggerDemoEvent() },
                        colors = ButtonDefaults.buttonColors(containerColor = AppPrimaryContainer),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Demo Alerta", color = CyberCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Live Camera Feeds (List/Grid)
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    onlineCameras.forEach { camera ->
                        CameraFeedCard(
                            camera = camera,
                            onClick = { onPlayCamera(camera) },
                            onDismissAlert = { viewModel.dismissCameraAlert(camera.id) }
                        )
                    }
                }
            }
        }

        // Recent Activity Section Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Atividade Recente",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                TextButton(onClick = onNavigateToEvents) {
                    Text("VER TUDO", color = CyberCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Recent Activity Table/List
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    // Header Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("HORA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(1f))
                        Text("CÂMERA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(1.5f))
                        Text("EVENTO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(2f))
                        Text("GRAVADO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    }

                    HorizontalDivider(color = CyberBorder, thickness = 1.dp)

                    // Events Rows
                    val recentEvents = events.take(3)
                    if (recentEvents.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Nenhum evento gravado recente.",
                                color = TextMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        recentEvents.forEach { event ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = event.timeLabel,
                                    fontSize = 13.sp,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )

                                Text(
                                    text = event.cameraName,
                                    fontSize = 13.sp,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1.5f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Box(
                                    modifier = Modifier
                                        .weight(2f)
                                        .padding(end = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (event.isAThreat) ThreatRed.copy(alpha = 0.15f)
                                                else CyberCyan.copy(alpha = 0.15f)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = event.badgeType,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (event.isAThreat) ThreatRed else CyberCyan,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .wrapContentWidth(Alignment.End)
                                ) {
                                    IconButton(
                                        onClick = { onPlayEvent(event) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PlayCircle,
                                            contentDescription = "Play Event Clip",
                                            tint = CyberCyan,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = CyberBorder.copy(alpha = 0.5f), thickness = 1.dp)
                        }
                    }
                }
            }
        }
        }
    }

    if (showQuickToast) {
        AlertDialog(
            onDismissRequest = { showQuickToast = false },
            title = { Text("Notificações EyeOnYou", color = TextPrimary) },
            text = {
                Text(
                    text = "Todas as conexões estão saudáveis. " +
                            if (activeAlertCount > 0) "Atenção: $activeAlertCount alerta detetado!" else "Nenhuma ameaça ativa de momento.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showQuickToast = false }) {
                    Text("OK", color = CyberCyan)
                }
            },
            containerColor = CyberSurface
        )
    }
}

@Composable
fun CameraFeedCard(
    camera: Camera,
    onClick: () -> Unit,
    onDismissAlert: () -> Unit
) {
    val borderColor = if (camera.hasActiveAlert) SecurityGold else CyberBorder
    val liveText = if (camera.hasActiveAlert) "MOVIMENTO" else "LIVE"
    val liveColor = if (camera.hasActiveAlert) SecurityGold else CyberCyan

    val cardInteraction = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        interactionSource = cardInteraction,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(cardInteraction),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = CyberSurface)
    ) {
        Column {
            // Camera Stream Visual Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(Color.Black)
            ) {
                // Background simulated feed image
                val imgRes = if (camera.name == "CAIXA 1") R.drawable.img_caixa else R.drawable.img_suspect
                Image(
                    painter = painterResource(id = imgRes),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = if (camera.hasActiveAlert) 0.8f else 0.9f
                )

                // TV / CCTV Scanlines simulation
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val lineSpacing = 6.dp.toPx()
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = Color.Black.copy(alpha = 0.15f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                        y += lineSpacing
                    }
                }

                // AI Overlays (Boxes/polygons drawn on stream)
                if (camera.hasActiveAlert) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Alert rectangle in center
                        drawRect(
                            color = SecurityGold,
                            topLeft = Offset(size.width * 0.25f, size.height * 0.25f),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.5f, size.height * 0.5f),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Alert Badge centered in bounding box
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(4.dp))
                            .background(SecurityGold)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = camera.alertType ?: "MOVIMENTO SUSPEITO",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                }

                // Camera Details Overlaid
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Camera title
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(liveColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = camera.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    // Live Indicator badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(liveColor.copy(alpha = 0.2f))
                            .border(1.dp, liveColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = liveText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = liveColor
                        )
                    }
                }

                // Bottom timestamp overlay
                val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                Text(
                    text = dateStr,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 4.dp)
                )

                // Quick dismiss alert button if active
                if (camera.hasActiveAlert) {
                    IconButton(
                        onClick = onDismissAlert,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                            .size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Verificado",
                            tint = SecurityGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CameraManagerScreen(viewModel: SurveillanceViewModel) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showPhoneCameraMonitor by remember { mutableStateOf(false) }
    var phoneCameraInitialSite by remember { mutableStateOf("Entrada") }

    val cameras by viewModel.cameras.collectAsStateWithLifecycle()
    val persons by viewModel.persons.collectAsStateWithLifecycle()
    val isScanningWifi by viewModel.isScanningWifi.collectAsStateWithLifecycle()
    val hasCompletedWifiScan by viewModel.hasCompletedWifiScan.collectAsStateWithLifecycle()
    val discoveredCams by viewModel.discoveredWifiCameras.collectAsStateWithLifecycle()
    val isAutoConnectEnabled by viewModel.isAutoConnectEnabled.collectAsStateWithLifecycle()
    val onvifOnboardingState by viewModel.onvifOnboardingState.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isLoadingCameras by viewModel.isLoadingCameras.collectAsStateWithLifecycle()
    val isSavingCamera by viewModel.isSavingCamera.collectAsStateWithLifecycle()

    var selectedCameraForZones by remember { mutableStateOf<Camera?>(null) }
    var selectedCameraForSite by remember { mutableStateOf<Camera?>(null) }
    var pendingDeleteCamera by remember { mutableStateOf<Camera?>(null) }

    val availableSites = remember(cameras, persons) {
        val set = LinkedHashSet<String>()
        set.addAll(SiteOptions.defaultSites)
        cameras.forEach { if (it.siteName.isNotBlank()) set.add(it.siteName) }
        persons.forEach { set.addAll(it.forbiddenSitesList()) }
        set.toList()
    }

    // Automatically launch ONVIF WS-Discovery once when entering Cameras screen
    LaunchedEffect(Unit) {
        if (!hasCompletedWifiScan && !isScanningWifi) {
            viewModel.startWifiCameraScan()
        }
    }

    // Form inputs for manual add camera (never pre-fill guessed usernames/passwords)
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var selectedSite by remember { mutableStateOf(SiteOptions.defaultSites.first()) }
    var ip by remember { mutableStateOf("") }
    var rtspUrl by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("554") }
    var protocol by remember { mutableStateOf("ONVIF") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val testState by viewModel.testConnectionState.collectAsStateWithLifecycle()

    if (showPhoneCameraMonitor) {
        PhoneCameraMonitorScreen(
            viewModel = viewModel,
            initialSite = phoneCameraInitialSite,
            onBack = { showPhoneCameraMonitor = false }
        )
    } else if (selectedCameraForZones != null) {
        ZoneConfigurationScreen(
            camera = selectedCameraForZones!!,
            viewModel = viewModel,
            onBack = { selectedCameraForZones = null }
        )
    } else if (showAddDialog) {
        BackHandler {
            showAddDialog = false
            viewModel.resetTestConnectionState()
        }
        // Add camera screen inside a full viewport scrollable layout matching Screen 5
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            // Screen Header with back arrow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                IconButton(onClick = {
                    showAddDialog = false
                    viewModel.resetTestConnectionState()
                }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = TextPrimary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Adicionar Nova Câmera",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }

            // Connection tester results
            when (testState) {
                is TestState.Testing -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CyberSurface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        border = BorderStroke(1.dp, CyberCyan)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = CyberCyan, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text("A testar conexão com o dispositivo IP...", color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                }
                is TestState.Success -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CyberSurface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        border = BorderStroke(1.dp, SecurityGreen)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SecurityGreen)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text((testState as TestState.Success).message, color = SecurityGreen, fontSize = 14.sp)
                        }
                    }
                }
                is TestState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CyberSurface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ThreatRed)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Error, contentDescription = null, tint = ThreatRed)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text((testState as TestState.Error).message, color = ThreatRed, fontSize = 14.sp)
                        }
                    }
                }
                else -> {}
            }

            // Camera connection form fields
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("NOME DA CÂMERA") },
                placeholder = { Text("Ex: Entrada Principal") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .testTag("camera_name_field")
            )

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("LOCALIZAÇÃO") },
                placeholder = { Text("Ex: Corredor A") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .testTag("camera_location_field")
            )

            OutlinedTextField(
                value = ip,
                onValueChange = {
                    ip = it
                    rtspUrl = "rtsp://$it:${port}/stream1"
                },
                label = { Text("ENDEREÇO IP / URL RTSP") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .testTag("camera_ip_field")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = port,
                    onValueChange = {
                        port = it
                        rtspUrl = "rtsp://$ip:${it}/stream1"
                    },
                    label = { Text("PORTA") },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                // Protocol Dropdown simulated with field selection
                var isProtoExpanded by remember { mutableStateOf(false) }
                Box(modifier = Modifier.weight(1.5f)) {
                    ExposedDropdownMenuBox(
                        expanded = isProtoExpanded,
                        onExpandedChange = { isProtoExpanded = !isProtoExpanded }
                    ) {
                        OutlinedTextField(
                            value = protocol,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("PROTOCOLO") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isProtoExpanded) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = isProtoExpanded,
                            onDismissRequest = { isProtoExpanded = false },
                            modifier = Modifier.background(CyberSurface)
                        ) {
                            DropdownMenuItem(
                                text = { Text("ONVIF", color = TextPrimary) },
                                onClick = {
                                    protocol = "ONVIF"
                                    isProtoExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("RTSP", color = TextPrimary) },
                                onClick = {
                                    protocol = "RTSP"
                                    isProtoExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("P2P", color = TextPrimary) },
                                onClick = {
                                    protocol = "P2P"
                                    isProtoExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("UTILIZADOR (opcional)") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("PALAVRA-PASSE (guardada cifrada)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            )

            Text(
                text = "SÍTIO DA CÂMARA",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                availableSites.forEach { site ->
                    FilterChip(
                        selected = selectedSite.equals(site, ignoreCase = true),
                        onClick = { selectedSite = site },
                        label = { Text(site, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberCyan.copy(alpha = 0.25f),
                            selectedLabelColor = CyberCyan,
                            containerColor = CyberSurface,
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            // Submit Buttons
            Button(
                onClick = { viewModel.testCameraConnection(ip, rtspUrl, port.toIntOrNull() ?: 554) },
                colors = ButtonDefaults.buttonColors(containerColor = CyberSurface),
                border = BorderStroke(1.dp, CyberCyan),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("test_camera_connection_button")
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = CyberCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Testar Conexão", color = CyberCyan, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            EyeButton(
                onClick = {
                    if (name.isNotBlank() && ip.isNotBlank()) {
                        viewModel.addCamera(
                            name = name,
                            location = location.ifBlank { selectedSite },
                            ip = ip,
                            rtsp = rtspUrl,
                            port = port.toIntOrNull() ?: 554,
                            protocol = protocol,
                            user = username,
                            pass = password,
                            siteName = selectedSite
                        ) { ok, _ ->
                            if (ok) {
                                showAddDialog = false
                                viewModel.resetTestConnectionState()
                                name = ""
                                location = ""
                                ip = ""
                                rtspUrl = ""
                                username = ""
                                password = ""
                            }
                        }
                    }
                },
                enabled = name.isNotBlank() && ip.isNotBlank(),
                isLoading = isSavingCamera,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("save_camera_button")
            ) {
                Icon(Icons.Outlined.Save, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Guardar Câmera", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Subnet Scan Segment (WS-Discovery)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Câmaras ONVIF no Wi-Fi",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                IconButton(
                    onClick = { viewModel.startWifiCameraScan() },
                    enabled = !isScanningWifi
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Procurar novamente", tint = CyberCyan)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (isScanningWifi) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = CyberCyan, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text("A procurar câmaras ONVIF (WS-Discovery) no Wi-Fi local...", color = TextSecondary, fontSize = 13.sp)
                        }
                    } else if (discoveredCams.isEmpty()) {
                        Text(
                            text = "Nenhuma câmara ONVIF respondeu neste Wi-Fi. Pode usar a câmara do telefone ou continuar a introduzir o endereço acima.",
                            color = TextMuted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                        OutlinedButton(
                            onClick = {
                                showAddDialog = false
                                phoneCameraInitialSite = selectedSite
                                showPhoneCameraMonitor = true
                            },
                            border = BorderStroke(1.dp, CyberCyan),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Smartphone, contentDescription = null, tint = CyberCyan)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Usar câmara do telefone", color = CyberCyan, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        discoveredCams.forEach { dCam ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showAddDialog = false
                                        viewModel.startOnvifOnboarding(dCam)
                                    }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Outlined.Videocam, contentDescription = null, tint = CyberCyan)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(dCam.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(dCam.ip, color = TextSecondary, fontSize = 12.sp)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(AppPrimaryContainer)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(dCam.protocol, color = CyberCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            HorizontalDivider(color = CyberBorder, thickness = 1.dp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Informative Help Box
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = SecurityGold, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Certifique-se de que a câmera está conectada à mesma rede que este dispositivo para detecção automática.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    } else {
        // Main Cameras List Screen with integrated WiFi Scanner
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Gestão de Câmeras",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )

                    EyeButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Adicionar", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Registered Cameras Section
            item {
                Text(
                    text = "Câmeras Registadas",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if ((isSyncing || isLoadingCameras) && cameras.isEmpty()) {
                item {
                    ListSkeleton(count = 3, includeAvatar = false)
                }
            } else if (cameras.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.VideocamOff,
                        title = "Nenhuma câmera registada",
                        message = "Adicione uma câmera manualmente ou ligue uma câmara ONVIF abaixo.",
                        actionLabel = "Adicionar câmara",
                        actionIcon = Icons.Outlined.Add,
                        onAction = { showAddDialog = true },
                        actionTestTag = "empty_add_camera_button"
                    )
                }
            } else {
                items(cameras, key = { it.id }) { camera ->
                    val hasEncryptedCreds = remember(camera.id, camera.requiresAuth) {
                        viewModel.hasEncryptedCredentials(camera.id)
                    }
                    EyeCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(camera.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text(camera.location, fontSize = 13.sp, color = TextSecondary)
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (camera.isOnline) SecurityGreen.copy(alpha = 0.15f) else ThreatRed.copy(alpha = 0.15f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (camera.isOnline) "ONLINE" else "OFFLINE",
                                        color = if (camera.isOnline) SecurityGreen else ThreatRed,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(CyberCyan.copy(alpha = 0.15f))
                                        .border(1.dp, CyberCyan.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .clickable { selectedCameraForSite = camera }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Sítio: ${camera.siteName.ifBlank { "Escolher" }}",
                                        color = CyberCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (hasEncryptedCreds) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(SecurityGreen.copy(alpha = 0.15f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Credenciais cifradas",
                                            color = SecurityGreen,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = if (camera.isPhoneCamera) {
                                    "Câmara local do telefone"
                                } else {
                                    "IP: ${camera.ipAddress}   Porta: ${camera.port}   Protocolo: ${camera.protocol}"
                                },
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = { pendingDeleteCamera = camera }
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Eliminar Câmera", tint = ThreatRed)
                                }

                                OutlinedButton(
                                    onClick = { selectedCameraForSite = camera },
                                    border = BorderStroke(1.dp, CyberBorder),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("camera_site_button_${camera.id}")
                                ) {
                                    Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sítio", color = CyberCyan, fontSize = 13.sp)
                                }

                                if (camera.isPhoneCamera) {
                                    Button(
                                        onClick = {
                                            phoneCameraInitialSite = camera.siteName.ifBlank { "Entrada" }
                                            showPhoneCameraMonitor = true
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Abrir", color = MaterialTheme.colorScheme.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { viewModel.reconnectCamera(camera) },
                                        border = BorderStroke(1.dp, CyberBorder),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = SecurityGreen, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Religar", color = SecurityGreen, fontSize = 13.sp)
                                    }
                                }

                                Button(
                                    onClick = { selectedCameraForZones = camera },
                                    colors = ButtonDefaults.buttonColors(containerColor = AppPrimaryContainer),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Tune, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Configurar IA", color = CyberCyan, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Real ONVIF WS-Discovery Scan Segment
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Câmaras ONVIF no Wi-Fi",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    IconButton(
                        onClick = { viewModel.startWifiCameraScan() },
                        enabled = !isScanningWifi,
                        modifier = Modifier.testTag("scan_onvif_wifi_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Procurar câmaras ONVIF", tint = CyberCyan)
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = CyberSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Religar automaticamente", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("Voltar a ligar às câmaras guardadas nas próximas vezes.", color = TextSecondary, fontSize = 11.sp)
                            }
                            Switch(
                                checked = isAutoConnectEnabled,
                                onCheckedChange = { viewModel.toggleAutoConnect(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    uncheckedTrackColor = AppSurfaceSubtle
                                )
                            )
                        }

                        HorizontalDivider(color = CyberBorder, thickness = 1.dp, modifier = Modifier.padding(vertical = 8.dp))

                        if (isScanningWifi) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = CyberCyan, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(16.dp))
                                Text("A procurar câmaras ONVIF (WS-Discovery) no Wi-Fi local...", color = TextSecondary, fontSize = 13.sp)
                            }
                        } else if (discoveredCams.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (hasCompletedWifiScan) {
                                        "Nenhuma câmara ONVIF encontrada no Wi-Fi local."
                                    } else {
                                        "Toque no botão de atualizar para procurar câmaras ONVIF sem escrever o IP."
                                    },
                                    color = TextSecondary,
                                    fontSize = 13.sp
                                )

                                Button(
                                    onClick = {
                                        phoneCameraInitialSite = availableSites.firstOrNull() ?: "Entrada"
                                        showPhoneCameraMonitor = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .testTag("use_phone_camera_fallback_button")
                                ) {
                                    Icon(Icons.Outlined.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Usar câmara do telefone", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = { showAddDialog = true },
                                    border = BorderStroke(1.dp, CyberBorder),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("manual_camera_fallback_button")
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = TextPrimary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Introduzir endereço manualmente", color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Text(
                                text = "Toque numa câmara para ligar. Só pedimos utilizador e palavra-passe se a câmara exigir.",
                                color = SecurityGreen,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            discoveredCams.forEach { dCam ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.startOnvifOnboarding(dCam) }
                                        .padding(vertical = 12.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Outlined.Videocam, contentDescription = null, tint = CyberCyan)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(dCam.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("${dCam.ip}:${dCam.port}", color = TextSecondary, fontSize = 12.sp)
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(AppPrimaryContainer)
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(dCam.protocol, color = CyberCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Ligar câmara", tint = CyberCyan)
                                    }
                                }
                                HorizontalDivider(color = CyberBorder, thickness = 1.dp)
                            }
                        }
                    }
                }
            }

            // Quick Phone Camera Access Card
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = CyberSurface),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = SecurityGreen, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "As credenciais das câmaras ficam cifradas no telefone (Android Keystore) e a app nunca tenta adivinhar palavras-passe.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }

    // ONVIF tap onboarding dialog (asks credentials only if needed)
    OnvifOnboardingDialog(
        state = onvifOnboardingState,
        availableSites = availableSites,
        onSubmitCredentials = { user, pass -> viewModel.submitOnvifCredentials(user, pass) },
        onSaveCamera = { camName, site -> viewModel.saveOnvifCamera(camName, site) },
        onRetry = { viewModel.retryOnvifOnboarding() },
        onUseManualFallback = {
            viewModel.dismissOnvifOnboarding()
            showAddDialog = true
        },
        onUsePhoneCamera = {
            viewModel.dismissOnvifOnboarding()
            phoneCameraInitialSite = availableSites.firstOrNull() ?: "Entrada"
            showPhoneCameraMonitor = true
        },
        onDismiss = { viewModel.dismissOnvifOnboarding() }
    )

    // Edit camera site dialog
    selectedCameraForSite?.let { cam ->
        EditCameraSiteDialog(
            camera = cam,
            availableSites = availableSites,
            onSave = { site, autoReconnect ->
                viewModel.updateCameraSiteAndReconnect(cam, site, autoReconnect)
                selectedCameraForSite = null
            },
            onDismiss = { selectedCameraForSite = null }
        )
    }

    ConfirmActionDialog(
        visible = pendingDeleteCamera != null,
        title = "Confirmar?",
        message = pendingDeleteCamera?.let {
            "Tem a certeza que pretende eliminar a câmera \"${it.name}\"?"
        }.orEmpty(),
        confirmLabel = "Sim",
        cancelLabel = "Não",
        isDestructive = true,
        onConfirm = {
            pendingDeleteCamera?.let { viewModel.deleteCamera(it.id) }
            pendingDeleteCamera = null
        },
        onDismiss = { pendingDeleteCamera = null }
    )
}

@Composable
fun ZoneConfigurationScreen(
    camera: Camera,
    viewModel: SurveillanceViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(camera.id) {
        viewModel.selectCamera(camera.id)
    }

    val zones by viewModel.getZonesForCamera(camera.id).collectAsStateWithLifecycle(emptyList())

    var showAddZoneDialog by remember { mutableStateOf(false) }
    var pendingDeleteZone by remember { mutableStateOf<Zone?>(null) }
    var zoneName by remember { mutableStateOf("") }
    var zoneType by remember { mutableStateOf("Prateleira") }
    var sensitivity by remember { mutableFloatStateOf(3f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp)
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = TextPrimary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = "Configuração IA - ${camera.name}",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "Defina zonas sensíveis e parâmetros de deteção autónoma",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }
        }

        // Live video overlay visual helper for drawing zones
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
        ) {
            val imgRes = if (camera.name == "CAIXA 1") R.drawable.img_caixa else R.drawable.img_suspect
            Image(
                painter = painterResource(id = imgRes),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            // Draw current active zones
            Canvas(modifier = Modifier.fillMaxSize()) {
                zones.forEach { zone ->
                    drawRect(
                        color = CyberCyan,
                        topLeft = Offset(size.width * zone.relativeX, size.height * zone.relativeY),
                        size = androidx.compose.ui.geometry.Size(size.width * zone.relativeWidth, size.height * zone.relativeHeight),
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
            }

            // Interactive Drawing Prompt overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Zonas Sensíveis Ativas: ${zones.size}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Zonas de Monitorização",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Button(
                onClick = { showAddZoneDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Nova Zona", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (zones.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    icon = Icons.Outlined.Tune,
                    title = "Nenhuma zona configurada",
                    message = "Adicione uma zona sensível para monitorizar movimentos nesta câmera.",
                    actionLabel = "Nova Zona",
                    actionIcon = Icons.Outlined.Add,
                    onAction = { showAddZoneDialog = true }
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(zones) { zone ->
                    EyeCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(zone.name, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 16.sp)
                                Text("Categoria: ${zone.type}  •  Sensibilidade: ${zone.sensitivity}/5", color = TextSecondary, fontSize = 13.sp)
                            }

                            IconButton(
                                onClick = { pendingDeleteZone = zone }
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Apagar", tint = ThreatRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddZoneDialog) {
        AlertDialog(
            onDismissRequest = { showAddZoneDialog = false },
            title = { Text("Configurar Nova Zona", color = TextPrimary) },
            text = {
                Column {
                    OutlinedTextField(
                        value = zoneName,
                        onValueChange = { zoneName = it },
                        label = { Text("Nome da Zona (ex: Bebidas)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    )

                    OutlinedTextField(
                        value = zoneType,
                        onValueChange = { zoneType = it },
                        label = { Text("Tipo de Deteção (ex: Loitering, Movimento)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    )

                    Text("Sensibilidade do YOLO: ${sensitivity.toInt()}/5", color = TextSecondary, fontSize = 12.sp)
                    Slider(
                        value = sensitivity,
                        onValueChange = { sensitivity = it },
                        valueRange = 1f..5f,
                        steps = 3,
                        colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (zoneName.isNotBlank()) {
                            viewModel.addZoneToCamera(camera.id, zoneName, zoneType, sensitivity.toInt())
                            showAddZoneDialog = false
                            zoneName = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Adicionar Zona", color = MaterialTheme.colorScheme.onPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddZoneDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            },
            containerColor = CyberSurface
        )
    }

    ConfirmActionDialog(
        visible = pendingDeleteZone != null,
        title = "Confirmar?",
        message = pendingDeleteZone?.let {
            "Tem a certeza que pretende apagar a zona \"${it.name}\"?"
        }.orEmpty(),
        confirmLabel = "Sim",
        cancelLabel = "Não",
        isDestructive = true,
        onConfirm = {
            pendingDeleteZone?.let { viewModel.deleteZone(it.id) }
            pendingDeleteZone = null
        },
        onDismiss = { pendingDeleteZone = null }
    )
}

@Composable
fun EventHistoryScreen(
    viewModel: SurveillanceViewModel,
    onPlayEvent: (Event) -> Unit
) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isLoadingEvents by viewModel.isLoadingEvents.collectAsStateWithLifecycle()

    var activeFilter by remember { mutableStateOf("Todos") }

    val typeFilters = remember(events) {
        listOf("Todos") + events
            .map { it.type.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    LaunchedEffect(typeFilters) {
        if (activeFilter != "Todos" && activeFilter !in typeFilters) {
            activeFilter = "Todos"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text(
            text = "Histórico de Eventos",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Filters pills row — built from the Supabase events.type column
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // "Hoje" filter button
            Button(
                onClick = { viewModel.reloadEvents() },
                colors = ButtonDefaults.buttonColors(containerColor = AppPrimaryContainer),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp), tint = CyberCyan)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Hoje", color = CyberCyan, fontSize = 13.sp)
            }

            // "Filtros" icon button (resets to Todos)
            IconButton(
                onClick = { activeFilter = "Todos" },
                modifier = Modifier.background(AppSurfaceSubtle, CircleShape)
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = "Limpar filtro", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }

            typeFilters.forEach { filter ->
                val isSelected = activeFilter == filter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) CyberCyan else CyberSurface)
                        .border(1.dp, if (isSelected) CyberCyan else CyberBorder, RoundedCornerShape(18.dp))
                        .clickable { activeFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("event_filter_chip_${filter.lowercase().replace(" ", "_")}")
                ) {
                    Text(
                        text = filter,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Events List filtered strictly by the 'type' column
        val filteredEvents = if (activeFilter == "Todos") {
            events
        } else {
            events.filter { it.type.trim().equals(activeFilter, ignoreCase = true) }
        }

        if ((isSyncing || isLoadingEvents) && events.isEmpty()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { EventsSkeleton(count = 2) }
            }
        } else if (filteredEvents.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                EmptyStateCard(
                    icon = Icons.Outlined.History,
                    title = if (activeFilter == "Todos") "Nenhum evento registado" else "Sem resultados",
                    message = if (activeFilter == "Todos") {
                        "Quando houver deteções nas câmeras, os eventos aparecem aqui."
                    } else {
                        "Nenhum evento corresponde ao filtro selecionado."
                    },
                    actionLabel = if (activeFilter == "Todos") "Atualizar" else "Limpar filtro",
                    actionIcon = if (activeFilter == "Todos") Icons.Outlined.Refresh else Icons.Outlined.FilterAltOff,
                    onAction = {
                        if (activeFilter == "Todos") viewModel.reloadEvents() else activeFilter = "Todos"
                    },
                    actionTestTag = "empty_events_action_button"
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(filteredEvents) { event ->
                    EventCard(event = event, onPlay = { onPlayEvent(event) })
                }

                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {},
                        colors = ButtonDefaults.buttonColors(containerColor = CyberSurface),
                        border = BorderStroke(1.dp, CyberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("CARREGAR MAIS EVENTOS", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
fun EventCard(
    event: Event,
    onPlay: () -> Unit
) {
    EyeCard(
        onClick = onPlay,
        border = BorderStroke(1.dp, if (event.isAThreat) ThreatRed.copy(alpha = 0.5f) else CyberBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Thumbnail with simulated AI overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(Color.Black)
            ) {
                val localFile = if (event.imageResId.startsWith("file:")) {
                    File(event.imageResId.removePrefix("file:")).takeIf { it.exists() }
                } else null

                if (localFile != null) {
                    AsyncImage(
                        model = localFile,
                        contentDescription = event.type,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    val imgRes = when (event.imageResId) {
                        "suspect" -> R.drawable.img_suspect
                        "caixa", "loitering" -> R.drawable.img_caixa
                        else -> R.drawable.img_suspect
                    }

                    Image(
                        painter = painterResource(id = imgRes),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                // Scanline effect
                Canvas(modifier = Modifier.fillMaxSize()) {
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = Color.Black.copy(alpha = 0.12f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                        y += 6.dp.toPx()
                    }
                }

                // Simulated YOLO/AI Bounding Box
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val boxColor = if (event.isAThreat) ThreatRed else CyberCyan
                    drawRect(
                        color = boxColor,
                        topLeft = Offset(size.width * 0.3f, size.height * 0.25f),
                        size = androidx.compose.ui.geometry.Size(size.width * 0.35f, size.height * 0.55f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Event Badge label
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (event.isAThreat) ThreatRed else CyberCyan)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = event.badgeType,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }

                // Event timestamp indicator overlay
                Text(
                    text = event.timeLabel,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            // Info details below video
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = event.type,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (event.isAThreat) SecurityGold else TextPrimary
                        )
                        Text(
                            text = event.cameraName,
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("Confiança", fontSize = 11.sp, color = TextMuted)
                        Text(
                            text = "${String.format("%.1f", event.confidence)}%",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (event.confidence > 90f) SecurityGreen else SecurityGold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Play action button
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(containerColor = AppPrimaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("VER CLIP", color = CyberCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(viewModel: SurveillanceViewModel) {
    val alertSettings by viewModel.alertSettings.collectAsStateWithLifecycle()
    val storageUsed by viewModel.storageUsedGb.collectAsStateWithLifecycle()
    val totalStorage by viewModel.totalStorageGb.collectAsStateWithLifecycle()
    val recordingsCount by viewModel.recordingsCount.collectAsStateWithLifecycle()
    val sentEmails by viewModel.sentEmailAlerts.collectAsStateWithLifecycle()
    val currentUserEmail by viewModel.currentUserEmail.collectAsStateWithLifecycle()
    val isGuestMode by viewModel.isGuestMode.collectAsStateWithLifecycle()
    val isSavingSettings by viewModel.isSavingSettings.collectAsStateWithLifecycle()

    val isTelescaleEnabled by viewModel.isTelescaleEnabled.collectAsStateWithLifecycle()
    val telescaleIp by viewModel.telescaleIp.collectAsStateWithLifecycle()
    val telescaleAuthKey by viewModel.telescaleAuthKey.collectAsStateWithLifecycle()
    val telescaleStatus by viewModel.telescaleStatus.collectAsStateWithLifecycle()

    var emailsInput by remember { mutableStateOf("") }
    var alertFreq by remember { mutableStateOf("5") }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(alertSettings) {
        alertSettings?.let {
            emailsInput = it.emails
            alertFreq = it.alertFrequencyMinutes.toString()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Configurações Globais",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }

        // Circular Buffer Storage overview Card (Requirement 4)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Gravação Local (Buffer Circular)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Apaga automaticamente ficheiros antigos (FIFO) ao atingir limite.",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Storage progress indicator
                    val progress = storageUsed / totalStorage
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = CyberCyan,
                        trackColor = CyberBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${String.format("%.1f", storageUsed)} GB usados de ${totalStorage.toInt()} GB",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )

                        Text(
                            text = "$recordingsCount Segmentos (3m)",
                            color = CyberCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CyberBorder)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "ESTADO: Ativo e Saudável (FIFO a funcionar localmente)",
                            color = SecurityGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Telescale Secure Network Mesh Card
        item {
            var inputIp by remember(telescaleIp) { mutableStateOf(telescaleIp) }
            var inputKey by remember(telescaleAuthKey) { mutableStateOf(telescaleAuthKey) }

            Card(
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                border = BorderStroke(1.dp, CyberCyan),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.VpnLock,
                                contentDescription = "Telescale VPN",
                                tint = CyberCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Rede Segura Telescale",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Controle remoto de câmeras via VPN Mesh",
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        Switch(
                            checked = isTelescaleEnabled,
                            onCheckedChange = { viewModel.toggleTelescale(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = AppSurfaceSubtle
                            ),
                            modifier = Modifier.testTag("telescale_toggle")
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "A Telescale (Tailscale VPN) interliga as suas câmeras IP criptografadas de forma direta, permitindo o monitoramento e o controle seguro a partir de qualquer lugar com canal sempre ativo (Sempre ON).",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        lineHeight = 16.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = inputIp,
                        onValueChange = {
                            inputIp = it
                            viewModel.updateTelescaleConfig(it, inputKey)
                        },
                        label = { Text("ENDEREÇO IP TELESCALE") },
                        placeholder = { Text("Ex: 100.115.22.45") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("telescale_ip_input")
                    )

                    OutlinedTextField(
                        value = inputKey,
                        onValueChange = {
                            inputKey = it
                            viewModel.updateTelescaleConfig(inputIp, it)
                        },
                        label = { Text("CHAVE DE AUTENTICAÇÃO (AUTH KEY)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("telescale_key_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isTelescaleEnabled) SecurityGreen.copy(alpha = 0.15f) else CyberBorder)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isTelescaleEnabled) SecurityGreen else TextMuted)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ESTADO TELESCALE: ${if (isTelescaleEnabled) "Sempre On (Ligado)" else "Desativado"}",
                                color = if (isTelescaleEnabled) SecurityGreen else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isTelescaleEnabled) {
                            Text(
                                text = "IP ATIVO: $telescaleIp",
                                color = CyberCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Alerts config card (Requirement 6)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberSurface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Alertas Autónomos de IA",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = emailsInput,
                        onValueChange = { emailsInput = it },
                        label = { Text("Destinatários de E-mail (separados por vírgula)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = alertFreq,
                        onValueChange = { alertFreq = it },
                        label = { Text("Intervalo de Frequência de Alerta (Minutos)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyberCyan, unfocusedBorderColor = CyberBorder),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    EyeButton(
                        onClick = {
                            val settings = alertSettings ?: AlertSettings()
                            viewModel.updateAlertSettings(
                                settings.copy(
                                    emails = emailsInput,
                                    alertFrequencyMinutes = alertFreq.toIntOrNull() ?: 5
                                )
                            )
                        },
                        isLoading = isSavingSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("save_settings_button")
                    ) {
                        Text("Salvar Configurações", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Simulated Email Sent Log (Requirement 6 visualization)
        item {
            Text(
                text = "Fila de Envio de E-mails (Simulado)",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (sentEmails.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberSurface),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Nenhum e-mail de alerta disparado ainda.", color = TextMuted)
                    }
                }
            }
        } else {
            items(sentEmails) { emailLog ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberSurface),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Para: ${emailLog.recipients}", color = CyberCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(emailLog.timestamp))
                            Text(timeStr, color = TextMuted, fontSize = 11.sp)
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(emailLog.subject, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = emailLog.body,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                                .fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Logout segment
        item {
            Spacer(modifier = Modifier.height(16.dp))
            val logoutInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = { showLogoutConfirm = true },
                interactionSource = logoutInteraction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppAlertContainer,
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .pressScale(logoutInteraction)
                    .testTag("logout_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isGuestMode) "Sair do modo visitante" else "Terminar Sessão ($currentUserEmail)",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    ConfirmActionDialog(
        visible = showLogoutConfirm,
        title = "Confirmar?",
        message = if (isGuestMode) {
            "Pretende sair do modo visitante e voltar ao ecrã de entrada?"
        } else {
            "Pretende terminar sessão da sua conta ($currentUserEmail)?"
        },
        confirmLabel = "Sim",
        cancelLabel = "Não",
        isDestructive = false,
        onConfirm = {
            showLogoutConfirm = false
            viewModel.logout()
        },
        onDismiss = { showLogoutConfirm = false }
    )
}

// Custom simulated video player dialog showing overlays and scanlines
@Composable
fun SimulatedVideoPlayerDialog(
    title: String,
    subTitle: String,
    isLive: Boolean,
    imageResId: String,
    onDismiss: () -> Unit
) {
    var isPlaying by remember { mutableStateOf(true) }
    var speedMultiplier by remember { mutableIntStateOf(1) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = CyberSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Video Stream
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
                ) {
                    val localVideoFile = if (imageResId.startsWith("file:")) {
                        File(imageResId.removePrefix("file:")).takeIf { it.exists() }
                    } else null

                    if (localVideoFile != null) {
                        AsyncImage(
                            model = localVideoFile,
                            contentDescription = title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        val imgRes = when (imageResId) {
                            "suspect" -> R.drawable.img_suspect
                            "caixa", "loitering" -> R.drawable.img_caixa
                            else -> R.drawable.img_suspect
                        }

                        Image(
                            painter = painterResource(id = imgRes),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    // Video Playback/Scan effect
                    if (isPlaying) {
                        val infiniteTransition = rememberInfiniteTransition(label = "video")
                        val scanlineOffset by infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(3000, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "scan"
                        )

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Moving scan bar
                            val y = size.height * scanlineOffset
                            drawLine(
                                color = CyberCyan.copy(alpha = 0.4f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 3.dp.toPx()
                            )

                            // Security Grid Overlay
                            drawCircle(
                                color = CyberCyan.copy(alpha = 0.2f),
                                center = Offset(size.width / 2, size.height / 2),
                                radius = size.height * 0.4f,
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }

                    // Simulated live red dot
                    if (isLive && isPlaying) {
                        val infiniteTransition = rememberInfiniteTransition(label = "live_dot")
                        val alpha by infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(800, easing = LinearEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "dot_alpha"
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(ThreatRed.copy(alpha = alpha))
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("GRAVAÇÃO BUFFER", color = ThreatRed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Big Play Indicator Overlay if paused
                    if (!isPlaying) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = "Paused",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(64.dp)
                                .align(Alignment.Center)
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(subTitle, color = TextSecondary, fontSize = 13.sp)

                Spacer(modifier = Modifier.height(16.dp))

                // Control Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { isPlaying = !isPlaying }) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = CyberCyan,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    TextButton(onClick = {
                        speedMultiplier = when (speedMultiplier) {
                            1 -> 2
                            2 -> 4
                            else -> 1
                        }
                    }) {
                        Text(text = "${speedMultiplier}X", color = CyberCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Fechar",
                            tint = ThreatRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}
