package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.Person
import com.example.data.model.SiteOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EyeButton
import com.example.ui.components.EyeCard
import com.example.ui.components.EyeOutlinedButton
import com.example.ui.components.pressScale
import com.example.ui.theme.AppAlertContainer
import com.example.ui.theme.AppPrimaryContainer
import com.example.ui.theme.AppSuccess
import com.example.ui.theme.AppSuccessContainer
import com.example.ui.theme.AppSurfaceSubtle
import com.example.ui.theme.AppWarning
import com.example.ui.theme.AppWarningContainer
import com.example.ui.viewmodel.SurveillanceViewModel
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeopleScreen(viewModel: SurveillanceViewModel) {
    var selectedSection by remember { mutableIntStateOf(0) }
    var showAddResidentDialog by remember { mutableStateOf(false) }
    var showAddPersonDialog by remember { mutableStateOf(false) }

    val residents by viewModel.residentsWithFaces.collectAsStateWithLifecycle()
    val persons by viewModel.persons.collectAsStateWithLifecycle()
    val cameras by viewModel.cameras.collectAsStateWithLifecycle()
    val isSavingResident by viewModel.isSavingResident.collectAsStateWithLifecycle()
    val residentError by viewModel.residentError.collectAsStateWithLifecycle()

    val availableSites = remember(cameras, persons) {
        val all = LinkedHashSet<String>()
        all.addAll(SiteOptions.defaultSites)
        cameras.forEach { if (it.siteName.isNotBlank()) all.add(it.siteName) }
        persons.forEach { all.addAll(it.forbiddenSitesList()) }
        all.toList()
    }

    val totalFacesCount = remember(residents) { residents.sumOf { it.faces.size } }
    val restrictedCount = remember(persons) { persons.count { it.forbiddenSitesList().isNotEmpty() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Large title header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp)
        ) {
            Text(
                text = "Pessoas",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (selectedSection == 0) {
                    "Moradores autorizados e reconhecimento local"
                } else {
                    "Controlo de acesso e sítios proibidos"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Segmented selector: "Moradores / Sítios proibidos"
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Moradores", "Sítios proibidos").forEachIndexed { index, label ->
                    val isSelected = selectedSection == index
                    val tabInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { selectedSection = index },
                        interactionSource = tabInteraction,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .pressScale(tabInteraction)
                            .testTag(if (index == 0) "tab_moradores" else "tab_sitios_proibidos")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Two summary total cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedSection == 0) {
                PeopleMetricCard(
                    title = "Total moradores",
                    value = residents.size.toString(),
                    icon = Icons.Outlined.Groups,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                PeopleMetricCard(
                    title = "Fotos registadas",
                    value = totalFacesCount.toString(),
                    icon = Icons.Outlined.Face,
                    accentColor = AppSuccess,
                    modifier = Modifier.weight(1f)
                )
            } else {
                PeopleMetricCard(
                    title = "Total pessoas",
                    value = persons.size.toString(),
                    icon = Icons.Outlined.Badge,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                PeopleMetricCard(
                    title = "Com restrição",
                    value = restrictedCount.toString(),
                    icon = Icons.Outlined.Block,
                    accentColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Scrollable list section
        Box(modifier = Modifier.weight(1f)) {
            if (selectedSection == 0) {
                ResidentsContent(
                    viewModel = viewModel,
                    onAddResident = {
                        viewModel.clearResidentMessages()
                        showAddResidentDialog = true
                    }
                )
            } else {
                ForbiddenPersonsContent(
                    viewModel = viewModel,
                    onAddPerson = { showAddPersonDialog = true }
                )
            }
        }

        // Bottom primary button "+ Registar pessoa" (56dp height)
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            EyeButton(
                onClick = {
                    if (selectedSection == 0) {
                        viewModel.clearResidentMessages()
                        showAddResidentDialog = true
                    } else {
                        showAddPersonDialog = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .height(56.dp)
                    .testTag(if (selectedSection == 0) "add_resident_button" else "add_person_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Registar pessoa",
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }

    if (showAddResidentDialog) {
        AddResidentDialog(
            isSaving = isSavingResident,
            errorMessage = residentError,
            onDismiss = {
                if (!isSavingResident) {
                    viewModel.clearResidentMessages()
                    showAddResidentDialog = false
                }
            },
            onSave = { name, uris ->
                viewModel.saveResident(name = name, photoUris = uris) {
                    showAddResidentDialog = false
                }
            }
        )
    }

    if (showAddPersonDialog) {
        PersonEditorDialog(
            initialPerson = null,
            availableSites = availableSites,
            onDismiss = { showAddPersonDialog = false },
            onSave = { name, role, forbiddenSites, pickedUri, capturedBitmap ->
                viewModel.savePerson(
                    existing = null,
                    name = name,
                    role = role,
                    forbiddenSites = forbiddenSites,
                    pickedImageUri = pickedUri,
                    capturedBitmap = capturedBitmap
                )
                showAddPersonDialog = false
            }
        )
    }
}

@Composable
private fun PeopleMetricCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    EyeCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ForbiddenPersonsContent(
    viewModel: SurveillanceViewModel,
    onAddPerson: () -> Unit
) {
    val persons by viewModel.persons.collectAsStateWithLifecycle()
    val cameras by viewModel.cameras.collectAsStateWithLifecycle()

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingPerson by remember { mutableStateOf<Person?>(null) }
    var pendingDeletePerson by remember { mutableStateOf<Person?>(null) }

    val availableSites = remember(cameras, persons) {
        val all = LinkedHashSet<String>()
        all.addAll(SiteOptions.defaultSites)
        cameras.forEach { if (it.siteName.isNotBlank()) all.add(it.siteName) }
        persons.forEach { all.addAll(it.forbiddenSitesList()) }
        all.toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (persons.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Face,
                    title = "Nenhuma pessoa registada",
                    message = "Adicione nome, função, foto e sítios proibidos para ativar alertas.",
                    actionLabel = "Registar pessoa",
                    actionIcon = Icons.Outlined.Add,
                    onAction = onAddPerson,
                    actionTestTag = "empty_add_person_button"
                )
            }
        } else {
            items(persons, key = { it.id }) { person ->
                PersonCard(
                    person = person,
                    onEdit = {
                        editingPerson = person
                        showEditorDialog = true
                    },
                    onDelete = { pendingDeletePerson = person },
                    onTestAlert = { viewModel.triggerPersonForbiddenAlertTest(person) }
                )
            }
        }
    }

    if (showEditorDialog) {
        PersonEditorDialog(
            initialPerson = editingPerson,
            availableSites = availableSites,
            onDismiss = { showEditorDialog = false },
            onSave = { name, role, forbiddenSites, pickedUri, capturedBitmap ->
                viewModel.savePerson(
                    existing = editingPerson,
                    name = name,
                    role = role,
                    forbiddenSites = forbiddenSites,
                    pickedImageUri = pickedUri,
                    capturedBitmap = capturedBitmap
                )
                showEditorDialog = false
            }
        )
    }

    ConfirmActionDialog(
        visible = pendingDeletePerson != null,
        title = "Confirmar?",
        message = pendingDeletePerson?.let {
            "Tem a certeza que pretende remover ${it.name} e a respetiva foto guardada no telefone?"
        }.orEmpty(),
        confirmLabel = "Sim",
        cancelLabel = "Não",
        isDestructive = true,
        onConfirm = {
            pendingDeletePerson?.let { viewModel.deletePerson(it) }
            pendingDeletePerson = null
        },
        onDismiss = { pendingDeletePerson = null }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonCard(
    person: Person,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTestAlert: () -> Unit
) {
    val forbiddenList = person.forbiddenSitesList()
    val hasRestriction = forbiddenList.isNotEmpty()

    EyeCard(
        onClick = onEdit,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("person_card_${person.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(AppSurfaceSubtle)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (person.faceImagePath.isNotBlank() && File(person.faceImagePath).exists()) {
                        AsyncImage(
                            model = File(person.faceImagePath),
                            contentDescription = "Cara de ${person.name}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            Icons.Outlined.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = person.role.ifBlank { "Sem função definida" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = if (hasRestriction) AppAlertContainer else if (person.faceDescriptor.isNotBlank()) AppSuccessContainer else AppWarningContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = when {
                                hasRestriction -> "Restrito (${forbiddenList.size})"
                                person.faceDescriptor.isNotBlank() -> "Autorizado"
                                else -> "Sem foto facial"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                hasRestriction -> MaterialTheme.colorScheme.error
                                person.faceDescriptor.isNotBlank() -> AppSuccess
                                else -> AppWarning
                            },
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_person_${person.id}")) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Editar pessoa",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_person_${person.id}")) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Eliminar pessoa",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (forbiddenList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    forbiddenList.forEach { site ->
                        Surface(
                            color = AppAlertContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = site,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onTestAlert,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("test_person_alert_${person.id}")
                ) {
                    Icon(
                        Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = AppWarning,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Testar Alerta e Som",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonEditorDialog(
    initialPerson: Person?,
    availableSites: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        role: String,
        forbiddenSites: List<String>,
        pickedImageUri: Uri?,
        capturedBitmap: Bitmap?
    ) -> Unit
) {
    val context = LocalContext.current

    var name by remember { mutableStateOf(initialPerson?.name.orEmpty()) }
    var role by remember { mutableStateOf(initialPerson?.role.orEmpty()) }
    var selectedSites by remember { mutableStateOf(initialPerson?.forbiddenSitesList()?.toSet() ?: emptySet()) }
    var customSiteInput by remember { mutableStateOf("") }
    var siteChoices by remember { mutableStateOf(availableSites) }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cameraPermissionMessage by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedImageUri = uri
            capturedBitmap = null
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            capturedBitmap = bitmap
            pickedImageUri = null
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionMessage = null
            takePictureLauncher.launch(null)
        } else {
            cameraPermissionMessage = "Permissão de câmara recusada. Pode escolher uma foto da galeria."
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(14.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (initialPerson == null) "Registar Pessoa" else "Editar Pessoa",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(AppSurfaceSubtle)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            capturedBitmap != null -> AsyncImage(
                                model = capturedBitmap,
                                contentDescription = "Foto capturada",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            pickedImageUri != null -> AsyncImage(
                                model = pickedImageUri,
                                contentDescription = "Foto selecionada",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            initialPerson?.faceImagePath?.isNotBlank() == true && File(initialPerson.faceImagePath).exists() -> AsyncImage(
                                model = File(initialPerson.faceImagePath),
                                contentDescription = "Foto atual",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            else -> Icon(
                                Icons.Outlined.Face,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    takePictureLauncher.launch(null)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("capture_person_face_button")
                        ) {
                            Icon(
                                Icons.Outlined.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Tirar Foto",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pick_person_face_button")
                        ) {
                            Icon(
                                Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Galeria",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                cameraPermissionMessage?.let { msg ->
                    Text(msg, color = AppWarning, style = MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome completo") },
                    placeholder = { Text("Ex: Carlos M.") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("person_name_input")
                )

                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Função") },
                    placeholder = { Text("Ex: Estafeta, Visitante, Técnico") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("person_role_input")
                )

                Text(
                    text = "Marcar sítios proibidos",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    siteChoices.forEach { site ->
                        val isForbidden = selectedSites.any { it.equals(site, ignoreCase = true) }
                        FilterChip(
                            selected = isForbidden,
                            onClick = {
                                selectedSites = if (isForbidden) {
                                    selectedSites.filterNot { it.equals(site, ignoreCase = true) }.toSet()
                                } else {
                                    selectedSites + site
                                }
                            },
                            label = {
                                Text(
                                    text = site,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = if (isForbidden) {
                                {
                                    Icon(
                                        Icons.Outlined.Block,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppAlertContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.error,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.error,
                                containerColor = MaterialTheme.colorScheme.background,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = customSiteInput,
                        onValueChange = { customSiteInput = it },
                        label = { Text("Outro sítio") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    FilledTonalIconButton(
                        onClick = {
                            val trimmed = customSiteInput.trim()
                            if (trimmed.isNotEmpty()) {
                                if (siteChoices.none { it.equals(trimmed, ignoreCase = true) }) {
                                    siteChoices = siteChoices + trimmed
                                }
                                selectedSites = selectedSites + trimmed
                                customSiteInput = ""
                            }
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = AppPrimaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Adicionar sítio")
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    EyeOutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                    ) {
                        Text("Cancelar", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    EyeButton(
                        onClick = {
                            onSave(name.trim(), role.trim(), selectedSites.toList(), pickedImageUri, capturedBitmap)
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("save_person_button")
                    ) {
                        Text("Guardar", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
