package app.levior.core.data.repo

import app.levior.core.data.db.HistoryDao
import app.levior.core.data.db.HistoryLocationEntity
import app.levior.core.data.db.SavedPlaceDao
import app.levior.core.data.db.SavedPlaceEntity
import app.levior.core.data.db.SavedRouteDao
import app.levior.core.data.db.SavedRouteEntity
import app.levior.core.model.CoordinateConverter
import app.levior.core.model.GeoPoint
import app.levior.core.model.HistoryEntry
import app.levior.core.model.RoutePointCompactCodec
import app.levior.core.model.SavedPlace
import app.levior.core.model.SavedRoute
import app.levior.core.model.SimulatedRoute
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaceRepository @Inject constructor(
    private val savedPlaceDao: SavedPlaceDao,
    private val savedRouteDao: SavedRouteDao,
    private val historyDao: HistoryDao,
) {
    fun observeSavedPlaces(): Flow<List<SavedPlace>> =
        savedPlaceDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeSavedRoutes(): Flow<List<SavedRoute>> =
        savedRouteDao.observeAll().map { list ->
            list.map { it.toDomain() }.filter { it.route.isPlayable }
        }

    fun observeHistory(limit: Int = 100): Flow<List<HistoryEntry>> =
        historyDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    suspend fun savePlace(
        name: String,
        address: String,
        point: GeoPoint,
        groupName: String = "",
        pinned: Boolean = false,
    ): Long {
        val wgs = point.toWgs84()
        val now = System.currentTimeMillis()
        return savedPlaceDao.upsert(
            SavedPlaceEntity(
                name = name.ifBlank { "未命名落点" },
                address = address,
                latitudeWgs84 = wgs.latitude,
                longitudeWgs84 = wgs.longitude,
                groupName = groupName.trim(),
                pinned = pinned,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
        )
    }

    suspend fun togglePin(place: SavedPlace) {
        savedPlaceDao.setPinned(place.id, !place.pinned, System.currentTimeMillis())
    }

    suspend fun renamePlace(id: Long, newName: String, groupName: String) {
        savedPlaceDao.updateMetadata(
            id = id,
            name = newName.trim().ifBlank { "未命名落点" },
            groupName = groupName.trim(),
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun deleteSavedPlace(id: Long) {
        savedPlaceDao.deleteById(id)
    }

    suspend fun importSavedPlaces(places: List<SavedPlace>): Int {
        if (places.isEmpty()) return 0
        val existing = observeSavedPlaces().first()
        var inserted = 0
        for (item in places) {
            val wgs = item.point.toWgs84()
            val duplicate = existing.any { ex ->
                ex.name.equals(item.name, ignoreCase = true) &&
                    CoordinateConverter.distanceMeters(ex.point, wgs) < 5.0
            }
            if (!duplicate) {
                savePlace(
                    name = item.name,
                    address = item.address,
                    point = wgs,
                    groupName = item.groupName,
                    pinned = item.pinned,
                )
                inserted++
            }
        }
        return inserted
    }

    suspend fun saveRoute(
        route: SimulatedRoute,
        groupName: String = "",
        pinned: Boolean = false,
    ): Long {
        val now = System.currentTimeMillis()
        return savedRouteDao.upsert(
            SavedRouteEntity(
                name = route.name.trim().ifBlank { "未命名路线" },
                encodedPoints = RoutePointCompactCodec.encode(route.waypoints, route.waypointElevations),
                totalDistanceMeters = route.totalDistanceMeters,
                source = route.source,
                groupName = groupName.trim(),
                pinned = pinned,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
        )
    }

    suspend fun toggleRoutePin(savedRoute: SavedRoute) {
        savedRouteDao.setPinned(savedRoute.id, !savedRoute.pinned, System.currentTimeMillis())
    }

    suspend fun renameRoute(id: Long, newName: String, groupName: String) {
        savedRouteDao.updateMetadata(
            id = id,
            name = newName.trim().ifBlank { "未命名路线" },
            groupName = groupName.trim(),
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun deleteSavedRoute(id: Long) {
        savedRouteDao.deleteById(id)
    }

    suspend fun recordHistory(name: String, address: String, point: GeoPoint, retentionDays: Int = 30) {
        val wgs = point.toWgs84()
        val now = System.currentTimeMillis()
        historyDao.insert(
            HistoryLocationEntity(
                name = name.ifBlank { wgs.formatTabular(5) },
                address = address,
                latitudeWgs84 = wgs.latitude,
                longitudeWgs84 = wgs.longitude,
                usedAtEpochMs = now,
            )
        )
        if (retentionDays > 0) {
            val cutoff = now - retentionDays * 86_400_000L
            historyDao.deleteOlderThan(cutoff)
        }
    }

    suspend fun deleteHistoryEntry(id: Long) {
        historyDao.deleteById(id)
    }

    suspend fun clearHistory() {
        historyDao.clearAll()
    }
}
