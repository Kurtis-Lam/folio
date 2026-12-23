package com.folio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PlaceName(val district: String, val city: String)

internal object PlaceRepository {
    private const val PREFS_NAME = "folio_places"
    private const val NONE = ""
    private val memory = ConcurrentHashMap<Long, String>()

    suspend fun placeFor(context: Context, item: MediaItem): PlaceName? = withContext(Dispatchers.IO) {
        if (item.isVideo) return@withContext null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cached = memory[item.id] ?: prefs.getString(item.id.toString(), null)
        val value = cached ?: lookup(context, item)?.also {
            prefs.edit().putString(item.id.toString(), it).apply()
        }
        if (value != null) memory[item.id] = value
        decode(value)
    }

    suspend fun districtFor(context: Context, items: List<MediaItem>): String? {
        for (item in items.asSequence().filterNot { it.isVideo }.take(8)) {
            val place = placeFor(context, item)
            if (place != null) return place.district
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun lookup(context: Context, item: MediaItem): String? {
        val location = MediaRepository.readExifLatLng(context.contentResolver, item.uri) ?:
            return NONE.takeIf {
                context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED
            }
        if (!Geocoder.isPresent()) return null
        return runCatching {
            val address = Geocoder(context).getFromLocation(location.first, location.second, 1)?.firstOrNull()
                ?: return@runCatching null
            val district = address.subLocality ?: address.subAdminArea ?: address.locality ?: address.adminArea
            val city = address.locality ?: address.adminArea ?: address.subAdminArea ?: district
            if (district == null || city == null) NONE else "$district\n$city"
        }.getOrNull()
    }

    private fun decode(value: String?): PlaceName? {
        if (value.isNullOrEmpty()) return null
        val parts = value.split('\n')
        return if (parts.size == 2) PlaceName(parts[0], parts[1]) else null
    }
}