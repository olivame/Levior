package app.levior.core.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.HistoryEntry
import app.levior.core.model.RoutePointCompactCodec
import app.levior.core.model.SavedPlace
import app.levior.core.model.SavedRoute
import app.levior.core.model.SimulatedRoute

@Entity(tableName = "saved_places")
data class SavedPlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val address: String,
    val latitudeWgs84: Double,
    val longitudeWgs84: Double,
    val groupName: String,
    val pinned: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
) {
    fun toDomain(): SavedPlace = SavedPlace(
        id = id,
        name = name,
        address = address,
        point = GeoPoint(latitudeWgs84, longitudeWgs84, CoordinateSystem.WGS84),
        groupName = groupName,
        pinned = pinned,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
    )
}

@Entity(tableName = "history_locations")
data class HistoryLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val address: String,
    val latitudeWgs84: Double,
    val longitudeWgs84: Double,
    val usedAtEpochMs: Long,
) {
    fun toDomain(): HistoryEntry = HistoryEntry(
        id = id,
        name = name,
        address = address,
        point = GeoPoint(latitudeWgs84, longitudeWgs84, CoordinateSystem.WGS84),
        usedAtEpochMs = usedAtEpochMs,
    )
}

@Entity(tableName = "saved_routes")
data class SavedRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val encodedPoints: String,
    val totalDistanceMeters: Double,
    val source: String,
    val groupName: String,
    val pinned: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
) {
    fun toDomain(): SavedRoute {
        val (pts, eles) = RoutePointCompactCodec.decode(encodedPoints)
        return SavedRoute(
            id = id,
            name = name,
            route = SimulatedRoute(
                name = name,
                waypoints = pts,
                totalDistanceMeters = totalDistanceMeters,
                source = source,
                waypointElevations = eles,
            ),
            groupName = groupName,
            pinned = pinned,
            createdAtEpochMs = createdAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
        )
    }
}
