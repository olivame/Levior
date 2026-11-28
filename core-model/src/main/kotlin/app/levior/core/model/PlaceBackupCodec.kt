package app.levior.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PlaceBackupPayload(
    val version: Int = 1,
    val exportedAtEpochMs: Long = 0L,
    val places: List<BackupPlaceItem> = emptyList(),
)

@Serializable
data class BackupPlaceItem(
    val name: String,
    val address: String = "",
    val latitude: Double,
    val longitude: Double,
    val system: CoordinateSystem = CoordinateSystem.WGS84,
    val groupName: String = "",
    val pinned: Boolean = false,
)

/**
 * Portable JSON backup/restore codec for Levior saved favorites.
 */
object PlaceBackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(places: List<SavedPlace>, nowEpochMs: Long = System.currentTimeMillis()): String {
        val payload = PlaceBackupPayload(
            version = 1,
            exportedAtEpochMs = nowEpochMs,
            places = places.map { p ->
                val wgs = p.point.toWgs84()
                BackupPlaceItem(
                    name = p.name,
                    address = p.address,
                    latitude = wgs.latitude,
                    longitude = wgs.longitude,
                    system = CoordinateSystem.WGS84,
                    groupName = p.groupName,
                    pinned = p.pinned,
                )
            },
        )
        return json.encodeToString(payload)
    }

    fun decode(rawJson: String): Result<List<SavedPlace>> = runCatching {
        val trimmed = rawJson.trim()
        val items = if (trimmed.startsWith("[")) {
            json.decodeFromString<List<BackupPlaceItem>>(trimmed)
        } else {
            json.decodeFromString<PlaceBackupPayload>(trimmed).places
        }
        items.mapNotNull { item ->
            val pt = GeoPoint(item.latitude, item.longitude, item.system)
                .takeIf { it.isValid }
                ?.toWgs84()
                ?: return@mapNotNull null
            SavedPlace(
                name = item.name.trim().ifBlank { "导入收藏" },
                address = item.address.trim(),
                point = pt,
                groupName = item.groupName.trim(),
                pinned = item.pinned,
            )
        }
    }
}
