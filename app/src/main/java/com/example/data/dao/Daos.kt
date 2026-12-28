package com.example.data.dao

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface StoreDao {
    @Query("SELECT * FROM stores ORDER BY id ASC")
    fun getAllStores(): Flow<List<Store>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStore(store: Store): Long

    @Query("DELETE FROM stores WHERE id = :id")
    suspend fun deleteStore(id: Long)

    @Query("DELETE FROM stores")
    suspend fun clearAllStores()
}

@Dao
interface CameraDao {
    @Query("SELECT * FROM cameras ORDER BY name ASC")
    fun getAllCameras(): Flow<List<Camera>>

    @Query("SELECT * FROM cameras WHERE storeId = :storeId ORDER BY name ASC")
    fun getCamerasByStore(storeId: Long): Flow<List<Camera>>

    @Query("SELECT * FROM cameras WHERE id = :id LIMIT 1")
    suspend fun getCameraById(id: Long): Camera?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCamera(camera: Camera): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCameras(cameras: List<Camera>)

    @Update
    suspend fun updateCamera(camera: Camera)

    @Query("DELETE FROM cameras WHERE id = :id")
    suspend fun deleteCamera(id: Long)

    @Query("DELETE FROM cameras")
    suspend fun clearAllCameras()
}

@Dao
interface ZoneDao {
    @Query("SELECT * FROM zones WHERE cameraId = :cameraId ORDER BY name ASC")
    fun getZonesForCamera(cameraId: Long): Flow<List<Zone>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertZone(zone: Zone): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertZones(zones: List<Zone>)

    @Query("DELETE FROM zones WHERE id = :id")
    suspend fun deleteZone(id: Long)

    @Query("DELETE FROM zones")
    suspend fun clearAllZones()
}

@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY timestamp DESC")
    fun getAllEvents(): Flow<List<Event>>

    @Query("SELECT * FROM events WHERE cameraId = :cameraId ORDER BY timestamp DESC")
    fun getEventsForCamera(cameraId: Long): Flow<List<Event>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: Event): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<Event>)

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteEvent(id: Long)

    @Query("DELETE FROM events")
    suspend fun clearAllEvents()
}

@Dao
interface AlertSettingsDao {
    @Query("SELECT * FROM alert_settings WHERE id = 1 LIMIT 1")
    fun getAlertSettingsFlow(): Flow<AlertSettings?>

    @Query("SELECT * FROM alert_settings WHERE id = 1 LIMIT 1")
    suspend fun getAlertSettings(): AlertSettings?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateAlertSettings(settings: AlertSettings)

    @Query("DELETE FROM alert_settings")
    suspend fun clearAllSettings()
}

@Dao
interface PersonDao {
    @Query("SELECT * FROM persons ORDER BY name ASC")
    fun getAllPersons(): Flow<List<Person>>

    @Query("SELECT * FROM persons WHERE id = :id LIMIT 1")
    suspend fun getPersonById(id: Long): Person?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPerson(person: Person): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersons(persons: List<Person>)

    @Update
    suspend fun updatePerson(person: Person)

    @Query("DELETE FROM persons WHERE id = :id")
    suspend fun deletePerson(id: Long)

    @Query("DELETE FROM persons")
    suspend fun clearAllPersons()
}

@Dao
interface ResidentDao {
    @Query("SELECT * FROM residents ORDER BY name ASC")
    fun getAllResidents(): Flow<List<Resident>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResident(resident: Resident): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResidents(residents: List<Resident>)

    @Query("DELETE FROM residents WHERE id = :id")
    suspend fun deleteResident(id: Long)

    @Query("DELETE FROM residents")
    suspend fun clearAllResidents()
}

@Dao
interface ResidentFaceDao {
    @Query("SELECT * FROM resident_faces ORDER BY id ASC")
    fun getAllResidentFaces(): Flow<List<ResidentFace>>

    @Query("SELECT * FROM resident_faces WHERE residentId = :residentId ORDER BY id ASC")
    suspend fun getFacesForResident(residentId: Long): List<ResidentFace>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResidentFace(face: ResidentFace): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResidentFaces(faces: List<ResidentFace>)

    @Query("DELETE FROM resident_faces WHERE residentId = :residentId")
    suspend fun deleteFacesForResident(residentId: Long)

    @Query("DELETE FROM resident_faces")
    suspend fun clearAllResidentFaces()
}

