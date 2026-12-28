package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stores")
data class Store(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val location: String
)

@Entity(tableName = "cameras")
data class Camera(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storeId: Long,
    val name: String,
    val location: String,
    val ipAddress: String,
    val rtspUrl: String,
    val port: Int = 554,
    val protocol: String = "ONVIF", // "ONVIF", "RTSP", "P2P" or "TELEFONE"
    val username: String = "",
    val password: String = "",
    val isOnline: Boolean = true,
    val hasActiveAlert: Boolean = false,
    val alertType: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val siteName: String = "",
    val isPhoneCamera: Boolean = false,
    val onvifXAddr: String = "",
    val requiresAuth: Boolean = false,
    val isAutoReconnect: Boolean = true
)

@Entity(tableName = "persons")
data class Person(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: String,
    val faceImagePath: String = "",
    val faceDescriptor: String = "", // Comma-separated normalized floats computed locally on-device
    val forbiddenSites: String = "", // Delimited by '|'
    val createdAt: Long = System.currentTimeMillis()
) {
    fun forbiddenSitesList(): List<String> =
        forbiddenSites.split("|").map { it.trim() }.filter { it.isNotEmpty() }

    fun isForbiddenAt(site: String): Boolean {
        val target = site.trim()
        if (target.isEmpty()) return false
        return forbiddenSitesList().any { it.equals(target, ignoreCase = true) }
    }
}

object SiteOptions {
    val defaultSites: List<String> = listOf(
        "Caixa",
        "Stock",
        "Cofre",
        "Escritório",
        "Entrada",
        "Corredor A",
        "Corredor B",
        "Cais de Descarga",
        "Área Técnica",
        "Perímetro Exterior"
    )

    fun encodeSites(sites: Collection<String>): String =
        sites.map { it.trim().replace("|", "") }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .joinToString("|")
}

@Entity(tableName = "zones")
data class Zone(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cameraId: Long,
    val name: String,
    val type: String, // "Prateleira", "Caixa", "Porta Traseira", "Stock", etc.
    val relativeX: Float = 0.1f,
    val relativeY: Float = 0.1f,
    val relativeWidth: Float = 0.5f,
    val relativeHeight: Float = 0.5f,
    val sensitivity: Int = 3, // 1 to 5
    val scheduleStart: String = "00:00",
    val scheduleEnd: String = "23:59",
    val isActive: Boolean = true
)

@Entity(tableName = "events")
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cameraId: Long,
    val cameraName: String,
    val zoneName: String,
    val type: String, // "MOVIMENTO SUSPEITO", "PERMANÊNCIA PROLONGADA", "ENTREGA DETECTADA", "INTRUSÃO DETECTADA", "POSSÍVEL ABANDONO"
    val badgeType: String, // "ALERTA CRÍTICO", "DETECÇÃO IA", "INFO", "ALERTA PERÍMETRO", "OBJECTO ISOLADO", "ALERTA DE MOVIMENTO"
    val confidence: Float, // percentage like 98.4f
    val timestamp: Long,
    val timeLabel: String, // "02:45:12 AM" or similar
    val imageResId: String, // ID or descriptor for simulated frame, or "file:<path>" for local captured photo
    val videoPath: String, // segment video path
    val isAThreat: Boolean = false,
    val isSynced: Boolean = true
)

@Entity(tableName = "alert_settings")
data class AlertSettings(
    @PrimaryKey val id: Long = 1,
    val emails: String = "gerente.maputo@empresa.co.mz", // Comma-separated
    val alertFrequencyMinutes: Int = 5,
    val isEmailAlertEnabled: Boolean = true,
    val isPushNotificationEnabled: Boolean = true,
    val isCriticalOnly: Boolean = false
)

@Entity(tableName = "residents")
data class Resident(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storeId: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "resident_faces")
data class ResidentFace(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storeId: Long = 0,
    val residentId: Long,
    val imagePath: String, // Supabase Storage path "<store_id>/file.jpg" or local absolute path in guest mode
    val embeddingCsv: String, // 128 comma-separated SFace floats
    val createdAt: Long = System.currentTimeMillis()
) {
    fun embeddingArray(): FloatArray {
        if (embeddingCsv.isBlank()) return FloatArray(0)
        return embeddingCsv.split(",")
            .mapNotNull { it.trim().toFloatOrNull() }
            .toFloatArray()
    }

    companion object {
        fun encodeEmbedding(values: FloatArray): String =
            values.joinToString(",") { it.toString() }
    }
}

data class ResidentWithFaces(
    val resident: Resident,
    val faces: List<ResidentFace>
)

