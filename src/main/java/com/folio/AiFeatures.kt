package com.folio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class PersonGroup(
    val id: String,
    val name: String,
    val thumbnailPath: String,
    val mediaIds: List<Long>
)

data class AiIndexState(
    val labelsByMediaId: Map<Long, List<String>> = emptyMap(),
    val people: List<PersonGroup> = emptyList(),
    val indexedCount: Int = 0,
    val scannedIds: Set<Long> = emptySet()
)

private data class FaceEmbeddingEntry(
    val mediaId: Long,
    val vector: FloatArray,
    val thumbPath: String
)

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { error ->
        if (cont.isActive) cont.resumeWithException(error)
    }
}

object AiIndexRepository {
    private const val PREFS_NAME = "folio_ai_index_v1"
    private const val KEY_LABELS = "labels_json"
    private const val KEY_PERSON_NAMES = "person_names_json"
    private const val KEY_PEOPLE = "people_json"
    private const val KEY_FACE_ENTRIES = "face_entries_json"
    private const val KEY_SCANNED_IDS = "scanned_ids_json"

    fun loadCached(context: Context): AiIndexState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val labelsMap = mutableMapOf<Long, List<String>>()
        runCatching {
            val obj = JSONObject(prefs.getString(KEY_LABELS, "{}") ?: "{}")
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = obj.getJSONArray(k)
                val list = buildList {
                    for (i in 0 until arr.length()) add(arr.getString(i))
                }
                k.toLongOrNull()?.let { labelsMap[it] = list }
            }
        }

        val namesMap = loadPersonNames(context)
        val people = mutableListOf<PersonGroup>()
        runCatching {
            val arr = JSONArray(prefs.getString(KEY_PEOPLE, "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.getString("id")
                val idsArr = o.getJSONArray("mediaIds")
                val ids = buildList {
                    for (j in 0 until idsArr.length()) add(idsArr.getLong(j))
                }
                people += PersonGroup(
                    id = id,
                    name = namesMap[id] ?: o.optString("name", "Person ${i + 1}"),
                    thumbnailPath = o.optString("thumb", ""),
                    mediaIds = ids
                )
            }
        }

        val scannedIds = mutableSetOf<Long>()
        runCatching {
            val arr = JSONArray(prefs.getString(KEY_SCANNED_IDS, "[]") ?: "[]")
            for (i in 0 until arr.length()) scannedIds.add(arr.getLong(i))
        }

        return AiIndexState(
            labelsByMediaId = labelsMap,
            people = people,
            indexedCount = scannedIds.size,
            scannedIds = scannedIds
        )
    }

    private fun loadCachedFaceEntries(context: Context): MutableList<FaceEmbeddingEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val entries = mutableListOf<FaceEmbeddingEntry>()
        runCatching {
            val arr = JSONArray(prefs.getString(KEY_FACE_ENTRIES, "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val vecArr = o.getJSONArray("vec")
                val vec = FloatArray(vecArr.length()) { vecArr.getDouble(it).toFloat() }
                entries += FaceEmbeddingEntry(
                    mediaId = o.getLong("mediaId"),
                    vector = vec,
                    thumbPath = o.optString("thumb", "")
                )
            }
        }
        return entries
    }

    fun renamePerson(context: Context, personId: String, newName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val names = loadPersonNames(context).toMutableMap()
        names[personId] = newName.trim().ifBlank { "Person" }
        val obj = JSONObject()
        names.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_PERSON_NAMES, obj.toString()).apply()
    }

    private fun loadPersonNames(context: Context): Map<String, String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val result = mutableMapOf<String, String>()
        runCatching {
            val obj = JSONObject(prefs.getString(KEY_PERSON_NAMES, "{}") ?: "{}")
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                result[k] = obj.getString(k)
            }
        }
        return result
    }

    suspend fun indexPhotos(
        context: Context,
        items: List<MediaItem>,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): AiIndexState = withContext(Dispatchers.IO) {
        val photos = items.filter { !it.isVideo }
        val photoIdSet = photos.mapTo(HashSet()) { it.id }
        val cached = loadCached(context)
        val labelsMap = cached.labelsByMediaId.toMutableMap()
        val scannedIds = cached.scannedIds.toMutableSet()
        val faceEntries = loadCachedFaceEntries(context)
            .filter { it.mediaId in photoIdSet }
            .toMutableList()
        val alreadyFaceScanned = faceEntries.mapTo(HashSet()) { it.mediaId }

        val toScan = photos.filter { it.id !in scannedIds }
        if (toScan.isEmpty()) {
            val namesMap = loadPersonNames(context)
            val clusters = clusterFaces(faceEntries, namesMap)
            return@withContext AiIndexState(
                labelsByMediaId = labelsMap,
                people = clusters,
                indexedCount = scannedIds.size,
                scannedIds = scannedIds
            )
        }

        val labeler = ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.55f)
                .build()
        )
        val faceDetector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .build()
        )

        val faceDir = File(context.filesDir, "face_thumbs").apply { mkdirs() }
        val total = photos.size
        var doneCount = photos.size - toScan.size

        try {
            toScan.forEach { item ->
                doneCount++
                withContext(Dispatchers.Main) {
                    onProgress(doneCount, total)
                }

                val bitmap = decodeScaledBitmap(context, item.uri, 640) ?: run {
                    scannedIds.add(item.id)
                    return@forEach
                }
                try {
                    val inputImage = InputImage.fromBitmap(bitmap, 0)

                    // 1. AI Image Labeling
                    if (!labelsMap.containsKey(item.id)) {
                        val labels = runCatching { labeler.process(inputImage).awaitResult() }
                            .getOrDefault(emptyList())
                            .map { it.text.lowercase() }
                            .distinct()
                        labelsMap[item.id] = labels
                    }

                    // 2. On-device Face Detection + lightweight appearance descriptor
                    if (item.id !in alreadyFaceScanned) {
                        val faces = runCatching { faceDetector.process(inputImage).awaitResult() }
                            .getOrDefault(emptyList())
                        faces.forEachIndexed { faceIdx, face ->
                            val box = clampRect(face.boundingBox, bitmap.width, bitmap.height)
                            if (box.width() >= 28 && box.height() >= 28) {
                                val crop = Bitmap.createBitmap(
                                    bitmap,
                                    box.left,
                                    box.top,
                                    box.width(),
                                    box.height()
                                )
                                val vector = computeFaceDescriptor(crop)
                                val thumbFile = File(faceDir, "face_${item.id}_$faceIdx.jpg")
                                if (!thumbFile.exists()) {
                                    val thumb = Bitmap.createScaledBitmap(crop, 160, 160, true)
                                    FileOutputStream(thumbFile).use { out ->
                                        thumb.compress(Bitmap.CompressFormat.JPEG, 85, out)
                                    }
                                    if (thumb !== crop) thumb.recycle()
                                }
                                crop.recycle()
                                faceEntries += FaceEmbeddingEntry(
                                    mediaId = item.id,
                                    vector = vector,
                                    thumbPath = thumbFile.absolutePath
                                )
                            }
                        }
                    }
                    scannedIds.add(item.id)
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            labeler.close()
            faceDetector.close()
        }

        // Cluster faces by cosine similarity
        val namesMap = loadPersonNames(context)
        val clusters = clusterFaces(faceEntries, namesMap)

        // Persist cache
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val labelsJson = JSONObject()
        labelsMap.forEach { (id, list) ->
            labelsJson.put(id.toString(), JSONArray(list))
        }
        val peopleJson = JSONArray()
        clusters.forEach { p ->
            peopleJson.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("thumb", p.thumbnailPath)
                    put("mediaIds", JSONArray(p.mediaIds))
                }
            )
        }
        val faceEntriesJson = JSONArray()
        faceEntries.forEach { e ->
            faceEntriesJson.put(
                JSONObject().apply {
                    put("mediaId", e.mediaId)
                    put("thumb", e.thumbPath)
                    put("vec", JSONArray(e.vector.map { it.toDouble() }))
                }
            )
        }
        val scannedJson = JSONArray()
        scannedIds.forEach { scannedJson.put(it) }
        prefs.edit()
            .putString(KEY_LABELS, labelsJson.toString())
            .putString(KEY_PEOPLE, peopleJson.toString())
            .putString(KEY_FACE_ENTRIES, faceEntriesJson.toString())
            .putString(KEY_SCANNED_IDS, scannedJson.toString())
            .apply()

        AiIndexState(
            labelsByMediaId = labelsMap,
            people = clusters,
            indexedCount = scannedIds.size,
            scannedIds = scannedIds
        )
    }

    fun search(
        query: String,
        items: List<MediaItem>,
        index: AiIndexState
    ): List<MediaItem> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return items

        // Match named people too
        val matchingPersonMediaIds = index.people
            .filter { p -> tokens.any { t -> p.name.lowercase().contains(t) } }
            .flatMap { it.mediaIds }
            .toSet()

        return items.filter { item ->
            val labels = index.labelsByMediaId[item.id].orEmpty()
            val searchable = buildString {
                append(item.name.lowercase())
                append(' ')
                append(item.bucketName.lowercase())
                append(' ')
                if (item.isVideo) append("video ") else append("photo image ")
                labels.forEach { append(it).append(' ') }
            }
            tokens.all { token ->
                searchable.contains(token) || item.id in matchingPersonMediaIds
            }
        }
    }

    private fun clusterFaces(
        entries: List<FaceEmbeddingEntry>,
        savedNames: Map<String, String>
    ): List<PersonGroup> {
        if (entries.isEmpty()) return emptyList()
        val centroids = mutableListOf<FloatArray>()
        val members = mutableListOf<MutableList<FaceEmbeddingEntry>>()

        val similarityThreshold = 0.86f
        for (entry in entries) {
            var bestIdx = -1
            var bestSim = -1f
            for (i in centroids.indices) {
                val sim = cosineSimilarity(centroids[i], entry.vector)
                if (sim > bestSim) {
                    bestSim = sim
                    bestIdx = i
                }
            }
            if (bestIdx >= 0 && bestSim >= similarityThreshold) {
                members[bestIdx].add(entry)
                centroids[bestIdx] = averageVectors(members[bestIdx].map { it.vector })
            } else {
                centroids.add(entry.vector.copyOf())
                members.add(mutableListOf(entry))
            }
        }

        return members
            .mapIndexed { idx, group ->
                val id = "person_${idx + 1}"
                val distinctMedia = group.map { it.mediaId }.distinct()
                PersonGroup(
                    id = id,
                    name = savedNames[id] ?: "Person ${idx + 1}",
                    thumbnailPath = group.first().thumbPath,
                    mediaIds = distinctMedia
                )
            }
            .sortedByDescending { it.mediaIds.size }
    }

    private fun computeFaceDescriptor(faceBitmap: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(faceBitmap, 16, 16, true)
        val grid = 4
        val cell = 4
        // 4x4 spatial cells x 3 normalized RGB averages = 48-D appearance vector
        val vec = FloatArray(grid * grid * 3)
        var offset = 0
        for (gy in 0 until grid) {
            for (gx in 0 until grid) {
                var rSum = 0f
                var gSum = 0f
                var bSum = 0f
                for (y in gy * cell until (gy + 1) * cell) {
                    for (x in gx * cell until (gx + 1) * cell) {
                        val px = scaled.getPixel(x, y)
                        rSum += ((px shr 16) and 0xFF) / 255f
                        gSum += ((px shr 8) and 0xFF) / 255f
                        bSum += (px and 0xFF) / 255f
                    }
                }
                val count = (cell * cell).toFloat()
                vec[offset++] = rSum / count
                vec[offset++] = gSum / count
                vec[offset++] = bSum / count
            }
        }
        if (scaled !== faceBitmap) scaled.recycle()

        // L2 normalize
        var norm = 0f
        for (v in vec) norm += v * v
        norm = sqrt(norm).coerceAtLeast(1e-6f)
        for (i in vec.indices) vec[i] /= norm
        return vec
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        return dot
    }

    private fun averageVectors(vectors: List<FloatArray>): FloatArray {
        val dim = vectors.first().size
        val out = FloatArray(dim)
        for (v in vectors) {
            for (i in 0 until dim) out[i] += v[i]
        }
        var norm = 0f
        for (v in out) norm += v * v
        norm = sqrt(norm).coerceAtLeast(1e-6f)
        for (i in out.indices) out[i] /= norm
        return out
    }

    private fun clampRect(rect: Rect, width: Int, height: Int): Rect {
        val left = max(0, rect.left)
        val top = max(0, rect.top)
        val right = min(width, rect.right)
        val bottom = min(height, rect.bottom)
        return Rect(left, top, right, bottom)
    }

    fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while (w / sample > maxDim * 2 || h / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }
}
