package com.example.data.repository

import com.example.data.dao.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

/**
 * Local Room cache mirroring the authenticated user's Supabase store data.
 * No mock/fake rows are seeded; all records come from Supabase (and local cache is cleared on logout).
 */
class SurveillanceRepository(
    private val storeDao: StoreDao,
    private val cameraDao: CameraDao,
    private val personDao: PersonDao,
    private val zoneDao: ZoneDao,
    private val eventDao: EventDao,
    private val alertSettingsDao: AlertSettingsDao,
    private val residentDao: ResidentDao,
    private val residentFaceDao: ResidentFaceDao
) {
    val allStores: Flow<List<Store>> = storeDao.getAllStores()
    val allCameras: Flow<List<Camera>> = cameraDao.getAllCameras()
    val allPersons: Flow<List<Person>> = personDao.getAllPersons()
    val allEvents: Flow<List<Event>> = eventDao.getAllEvents()
    val alertSettingsFlow: Flow<AlertSettings?> = alertSettingsDao.getAlertSettingsFlow()
    val allResidents: Flow<List<Resident>> = residentDao.getAllResidents()
    val allResidentFaces: Flow<List<ResidentFace>> = residentFaceDao.getAllResidentFaces()

    fun getCamerasByStore(storeId: Long): Flow<List<Camera>> = cameraDao.getCamerasByStore(storeId)
    fun getZonesForCamera(cameraId: Long): Flow<List<Zone>> = zoneDao.getZonesForCamera(cameraId)
    fun getEventsForCamera(cameraId: Long): Flow<List<Event>> = eventDao.getEventsForCamera(cameraId)

    suspend fun getAlertSettings(): AlertSettings? = alertSettingsDao.getAlertSettings()

    suspend fun saveAlertSettings(settings: AlertSettings) {
        alertSettingsDao.insertOrUpdateAlertSettings(settings)
    }

    suspend fun replaceStores(stores: List<Store>) {
        storeDao.clearAllStores()
        stores.forEach { storeDao.insertStore(it) }
    }

    suspend fun insertStore(store: Store): Long = storeDao.insertStore(store)

    suspend fun replaceCameras(cameras: List<Camera>) {
        cameraDao.clearAllCameras()
        if (cameras.isNotEmpty()) cameraDao.insertCameras(cameras)
    }

    suspend fun insertCamera(camera: Camera): Long = cameraDao.insertCamera(camera)

    suspend fun updateCamera(camera: Camera) = cameraDao.updateCamera(camera)

    suspend fun deleteCamera(id: Long) = cameraDao.deleteCamera(id)

    suspend fun replacePersons(persons: List<Person>) {
        personDao.clearAllPersons()
        if (persons.isNotEmpty()) personDao.insertPersons(persons)
    }

    suspend fun insertPerson(person: Person): Long = personDao.insertPerson(person)

    suspend fun updatePerson(person: Person) = personDao.updatePerson(person)

    suspend fun deletePerson(id: Long) = personDao.deletePerson(id)

    suspend fun replaceZones(zones: List<Zone>) {
        zoneDao.clearAllZones()
        if (zones.isNotEmpty()) zoneDao.insertZones(zones)
    }

    suspend fun insertZone(zone: Zone): Long = zoneDao.insertZone(zone)

    suspend fun deleteZone(id: Long) = zoneDao.deleteZone(id)

    suspend fun replaceEvents(events: List<Event>) {
        eventDao.clearAllEvents()
        if (events.isNotEmpty()) eventDao.insertEvents(events)
    }

    suspend fun insertEvent(event: Event): Long = eventDao.insertEvent(event)

    suspend fun clearAllEvents() = eventDao.clearAllEvents()

    suspend fun replaceResidents(residents: List<Resident>) {
        residentDao.clearAllResidents()
        if (residents.isNotEmpty()) residentDao.insertResidents(residents)
    }

    suspend fun insertResident(resident: Resident): Long = residentDao.insertResident(resident)

    suspend fun deleteResident(id: Long) = residentDao.deleteResident(id)

    suspend fun replaceResidentFaces(faces: List<ResidentFace>) {
        residentFaceDao.clearAllResidentFaces()
        if (faces.isNotEmpty()) residentFaceDao.insertResidentFaces(faces)
    }

    suspend fun insertResidentFace(face: ResidentFace): Long = residentFaceDao.insertResidentFace(face)

    suspend fun getFacesForResident(residentId: Long): List<ResidentFace> =
        residentFaceDao.getFacesForResident(residentId)

    suspend fun deleteFacesForResident(residentId: Long) =
        residentFaceDao.deleteFacesForResident(residentId)

    suspend fun clearAllLocalCache() {
        eventDao.clearAllEvents()
        zoneDao.clearAllZones()
        residentFaceDao.clearAllResidentFaces()
        residentDao.clearAllResidents()
        personDao.clearAllPersons()
        cameraDao.clearAllCameras()
        storeDao.clearAllStores()
        alertSettingsDao.clearAllSettings()
    }
}
