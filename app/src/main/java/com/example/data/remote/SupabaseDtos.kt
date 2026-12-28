package com.example.data.remote

import com.example.data.model.Camera
import com.example.data.model.Event
import com.example.data.model.Resident
import com.example.data.model.ResidentFace
import com.example.data.model.Store
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StoreDto(
    val id: Long? = null,
    @SerialName("owner_id") val ownerId: String? = null,
    val name: String,
    val location: String = ""
) {
    fun toEntity(): Store = Store(
        id = id ?: 0L,
        name = name,
        location = location
    )
}

@Serializable
data class StoreMemberDto(
    @SerialName("store_id") val storeId: Long,
    @SerialName("user_id") val userId: String? = null,
    val role: String? = null
)

@Serializable
data class CameraDto(
    val id: Long? = null,
    @SerialName("store_id") val storeId: Long,
    val name: String,
    val location: String = "",
    @SerialName("ip_address") val ipAddress: String = "",
    val port: Int = 554,
    val protocol: String = "ONVIF",
    @SerialName("is_online") val isOnline: Boolean = true,
    @SerialName("has_active_alert") val hasActiveAlert: Boolean = false,
    @SerialName("alert_type") val alertType: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    @SerialName("site_name") val siteName: String = "",
    @SerialName("is_phone_camera") val isPhoneCamera: Boolean = false,
    @SerialName("onvif_xaddr") val onvifXAddr: String = "",
    @SerialName("requires_auth") val requiresAuth: Boolean = false,
    @SerialName("is_auto_reconnect") val isAutoReconnect: Boolean = true
) {
    fun toEntity(rtspUrlFromSecret: String = ""): Camera = Camera(
        id = id ?: 0L,
        storeId = storeId,
        name = name,
        location = location,
        ipAddress = ipAddress,
        rtspUrl = rtspUrlFromSecret,
        port = port,
        protocol = protocol,
        username = "",
        password = "",
        isOnline = isOnline,
        hasActiveAlert = hasActiveAlert,
        alertType = alertType,
        timestamp = timestamp,
        siteName = siteName,
        isPhoneCamera = isPhoneCamera,
        onvifXAddr = onvifXAddr,
        requiresAuth = requiresAuth,
        isAutoReconnect = isAutoReconnect
    )

    companion object {
        fun fromEntity(camera: Camera, storeId: Long, includeId: Boolean = false): CameraDto = CameraDto(
            id = if (includeId && camera.id > 0L) camera.id else null,
            storeId = storeId,
            name = camera.name,
            location = camera.location,
            ipAddress = camera.ipAddress,
            port = camera.port,
            protocol = camera.protocol,
            isOnline = camera.isOnline,
            hasActiveAlert = camera.hasActiveAlert,
            alertType = camera.alertType,
            timestamp = camera.timestamp,
            siteName = camera.siteName,
            isPhoneCamera = camera.isPhoneCamera,
            onvifXAddr = camera.onvifXAddr,
            requiresAuth = camera.requiresAuth,
            isAutoReconnect = camera.isAutoReconnect
        )
    }
}

@Serializable
data class CameraSecretDto(
    @SerialName("store_id") val storeId: Long,
    @SerialName("camera_id") val cameraId: Long,
    @SerialName("rtsp_url") val rtspUrl: String
)

@Serializable
data class EventDto(
    val id: Long? = null,
    @SerialName("store_id") val storeId: Long,
    @SerialName("camera_id") val cameraId: Long = 0L,
    @SerialName("camera_name") val cameraName: String = "",
    @SerialName("zone_name") val zoneName: String = "",
    val type: String = "",
    @SerialName("badge_type") val badgeType: String = "",
    val confidence: Float = 0f,
    val timestamp: Long = System.currentTimeMillis(),
    @SerialName("time_label") val timeLabel: String = "",
    @SerialName("image_res_id") val imageResId: String = "suspect",
    @SerialName("video_path") val videoPath: String = "",
    @SerialName("is_a_threat") val isAThreat: Boolean = false,
    @SerialName("is_synced") val isSynced: Boolean = true
) {
    fun toEntity(): Event = Event(
        id = id ?: 0L,
        cameraId = cameraId,
        cameraName = cameraName,
        zoneName = zoneName,
        type = type,
        badgeType = badgeType.ifBlank { type },
        confidence = confidence,
        timestamp = timestamp,
        timeLabel = timeLabel,
        imageResId = imageResId,
        videoPath = videoPath,
        isAThreat = isAThreat,
        isSynced = isSynced
    )

    companion object {
        fun fromEntity(event: Event, storeId: Long): EventDto = EventDto(
            storeId = storeId,
            cameraId = event.cameraId,
            cameraName = event.cameraName,
            zoneName = event.zoneName,
            type = event.type,
            badgeType = event.badgeType,
            confidence = event.confidence,
            timestamp = event.timestamp,
            timeLabel = event.timeLabel,
            imageResId = event.imageResId,
            videoPath = event.videoPath,
            isAThreat = event.isAThreat,
            isSynced = true
        )
    }
}

@Serializable
data class AlertContactDto(
    val id: Long? = null,
    @SerialName("store_id") val storeId: Long,
    val email: String,
    val name: String? = null,
    @SerialName("is_active") val isActive: Boolean = true
)

@Serializable
data class ResidentDto(
    val id: Long? = null,
    @SerialName("store_id") val storeId: Long,
    val name: String
) {
    fun toEntity(): Resident = Resident(
        id = id ?: 0L,
        storeId = storeId,
        name = name
    )
}

@Serializable
data class ResidentFaceDto(
    val id: Long? = null,
    @SerialName("store_id") val storeId: Long,
    @SerialName("resident_id") val residentId: Long,
    @SerialName("image_path") val imagePath: String,
    val embedding: List<Float>
) {
    fun toEntity(): ResidentFace = ResidentFace(
        id = id ?: 0L,
        storeId = storeId,
        residentId = residentId,
        imagePath = imagePath,
        embeddingCsv = embedding.joinToString(",") { it.toString() }
    )
}
