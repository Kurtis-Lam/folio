package com.folio

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val dateAddedSec: Long,
    val dateTakenMs: Long,
    val sizeBytes: Long,
    val bucketId: String,
    val bucketName: String,
    val isVideo: Boolean,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val isTrashed: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val relativePath: String = "",
    val isFavorite: Boolean = false,
    val expiresSec: Long = 0L,
    val thumbUri: Uri? = null,
    val nasPath: String? = null
) {
    val timeMs: Long get() = if (dateTakenMs > 0L) dateTakenMs else dateAddedSec * 1000L
}

data class MediaAlbum(
    val bucketId: String,
    val name: String,
    val coverUri: Uri,
    val count: Int,
    val items: List<MediaItem>,
    val hasCustomCover: Boolean = false
)

object MediaRepository {

    suspend fun loadMedia(context: Context): List<MediaItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val items = mutableListOf<MediaItem>()
        items += queryCollection(
            resolver = resolver,
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            trashedOnly = false
        )
        items += queryCollection(
            resolver = resolver,
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            trashedOnly = false
        )
        items.sortedByDescending { it.timeMs }
    }

    suspend fun loadTrashed(context: Context): List<MediaItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val items = mutableListOf<MediaItem>()
        items += queryCollection(
            resolver = resolver,
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            trashedOnly = true
        )
        items += queryCollection(
            resolver = resolver,
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            trashedOnly = true
        )
        items.sortedByDescending { it.timeMs }
    }

    fun groupAlbums(items: List<MediaItem>): List<MediaAlbum> {
        return items.groupBy { it.bucketId }
            .mapNotNull { (bucketId, list) ->
                val sorted = list.sortedByDescending { it.timeMs }
                val latest = sorted.firstOrNull() ?: return@mapNotNull null
                MediaAlbum(
                    bucketId = bucketId,
                    name = latest.bucketName.ifBlank { "Other" },
                    coverUri = latest.uri,
                    count = sorted.size,
                    items = sorted
                )
            }
            .sortedByDescending { it.count }
    }

    suspend fun resolveLocations(context: Context, items: List<MediaItem>): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            items.map { item ->
                if (item.isVideo || (item.latitude != null && item.longitude != null)) {
                    item
                } else {
                    val latLng = readExifLatLng(resolver, item.uri)
                    if (latLng != null) {
                        item.copy(latitude = latLng.first, longitude = latLng.second)
                    } else {
                        item
                    }
                }
            }
        }

    fun readExifLatLng(resolver: ContentResolver, uri: Uri): Pair<Double, Double>? {
        return try {
            val mediaUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.setRequireOriginal(uri)
            } else {
                uri
            }
            resolver.openInputStream(mediaUri)?.use { stream ->
                val exif = ExifInterface(stream)
                val latLong = exif.latLong
                if (latLong != null && (latLong[0] != 0.0 || latLong[1] != 0.0)) {
                    latLong[0] to latLong[1]
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            try {
                resolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    val latLong = exif.latLong
                    if (latLong != null && (latLong[0] != 0.0 || latLong[1] != 0.0)) {
                        latLong[0] to latLong[1]
                    } else {
                        null
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    fun createTrashIntentSender(context: Context, uris: List<Uri>, trash: Boolean): IntentSender? {
        if (uris.isEmpty()) return null
        return MediaStore.createTrashRequest(context.contentResolver, uris, trash).intentSender
    }

    fun createDeleteIntentSender(context: Context, uris: List<Uri>): IntentSender? {
        if (uris.isEmpty()) return null
        return MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
    }

    fun createWriteIntentSender(context: Context, uris: List<Uri>): IntentSender? {
        if (uris.isEmpty()) return null
        return MediaStore.createWriteRequest(context.contentResolver, uris).intentSender
    }

    suspend fun moveToAlbum(context: Context, uris: List<Uri>, album: String): Int = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/$album/")
        }
        uris.count { uri ->
            runCatching { context.contentResolver.update(uri, values, null, null) > 0 }.getOrDefault(false)
        }
    }

    fun createFavoriteIntentSender(context: Context, uris: List<Uri>, favorite: Boolean): IntentSender? {
        if (uris.isEmpty()) return null
        return MediaStore.createFavoriteRequest(context.contentResolver, uris, favorite).intentSender
    }

    private fun queryCollection(
        resolver: ContentResolver,
        collection: Uri,
        isVideo: Boolean,
        trashedOnly: Boolean
    ): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.BUCKET_ID)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.IS_TRASHED)
            add(MediaStore.MediaColumns.IS_FAVORITE)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            add(MediaStore.MediaColumns.DATE_EXPIRES)
            if (isVideo) {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
        }.toTypedArray()

        val queryArgs = Bundle().apply {
            putInt(
                MediaStore.QUERY_ARG_MATCH_TRASHED,
                if (trashedOnly) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE
            )
            putStringArray(
                ContentResolver.QUERY_ARG_SORT_COLUMNS,
                arrayOf(MediaStore.MediaColumns.DATE_ADDED)
            )
            putInt(
                ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
            )
        }

        try {
            resolver.query(collection, projection, queryArgs, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val addedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val takenCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val trashedCol = cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                val favoriteCol = cursor.getColumnIndex(MediaStore.MediaColumns.IS_FAVORITE)
                val pathCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                val expiresCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES)
                val durationCol = if (isVideo) cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION) else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "media_$id" else "media_$id"
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: if (isVideo) "video/mp4" else "image/jpeg" else "image/jpeg"
                    val dateAdded = if (addedCol >= 0) cursor.getLong(addedCol) else 0L
                    val dateTaken = if (takenCol >= 0) cursor.getLong(takenCol) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) ?: "default" else "default"
                    val bucketName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol) ?: "Other" else "Other"
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val trashed = if (trashedCol >= 0) cursor.getInt(trashedCol) == 1 else trashedOnly
                    val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L

                    result += MediaItem(
                        id = id,
                        uri = uri,
                        name = name,
                        mimeType = mime,
                        dateAddedSec = dateAdded,
                        dateTakenMs = dateTaken,
                        sizeBytes = size,
                        bucketId = bucketId,
                        bucketName = bucketName,
                        isVideo = isVideo,
                        durationMs = duration,
                        width = width,
                        height = height,
                        isTrashed = trashed,
                        relativePath = if (pathCol >= 0) cursor.getString(pathCol) ?: "" else "",
                        isFavorite = favoriteCol >= 0 && cursor.getInt(favoriteCol) == 1,
                        expiresSec = if (expiresCol >= 0) cursor.getLong(expiresCol) else 0L
                    )
                }
            }
        } catch (_: SecurityException) {
            // Media permission not granted yet
        }
        return result
    }
}