package com.baldong.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.baldong.app.data.firebase.FirebaseSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object CloudBitmapCache {
    private val cache = object : LruCache<String, Bitmap>(24) {}

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) cache.put(key, bitmap)
    }
    fun remove(key: String) {
        cache.remove(key)
    }
}

/**
 * ☁️ Firebase Storage HTTPS URL / Base64 Data URI / 로컬 content:// URI 통합 비동기 비트맵 로더
 */
@Composable
fun rememberCloudImageBitmap(uriOrUrl: String?): Bitmap? {
    val context = LocalContext.current
    var bitmap by remember(uriOrUrl) {
        mutableStateOf(
            if (!uriOrUrl.isNullOrBlank()) CloudBitmapCache.get(uriOrUrl) else null
        )
    }

    LaunchedEffect(uriOrUrl) {
        if (uriOrUrl.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        val cached = CloudBitmapCache.get(uriOrUrl)
        if (cached != null && !cached.isRecycled) {
            bitmap = cached
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            try {
                if (uriOrUrl.startsWith("http://") || uriOrUrl.startsWith("https://")) {
                    val conn = (URL(uriOrUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 10000
                        doInput = true
                    }
                    try {
                        val bytes = conn.inputStream.use { it.readBytes() }
                        val orientation = FirebaseSyncManager.readExifOrientationFromBytes(bytes)
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        var sample = 1
                        while (bounds.outWidth / sample > 1280 || bounds.outHeight / sample > 1280) {
                            sample *= 2
                        }
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        if (decoded != null) FirebaseSyncManager.applyExifOrientation(decoded, orientation) else null
                    } finally {
                        conn.disconnect()
                    }
                } else {
                    FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, uriOrUrl)
                }
            } catch (_: Exception) {
                null
            }
        }
        if (loaded != null) {
            CloudBitmapCache.put(uriOrUrl, loaded)
            bitmap = loaded
        }
    }
    return bitmap
}

/**
 * 📸 갤러리 임시 content:// URI를 정방향 회전 보정 후 앱 내부 영구 저장소로 고유 파일명 저장 (다중 펫/영수증/후기 사진 보존)
 */
fun saveImageToInternalStorage(context: Context, uri: Uri, prefix: String = "img"): String? {
    return try {
        val uniqueSuffix = "${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}"
        val outputFile = File(context.filesDir, "${prefix}_${uniqueSuffix}.jpg")
        val oriented = FirebaseSyncManager.decodeSafeOrientedBitmap(context, uri, maxDim = 960, useRgb565 = false)
        if (oriented != null) {
            FileOutputStream(outputFile).use { output ->
                oriented.compress(Bitmap.CompressFormat.JPEG, 84, output)
            }
            if (!oriented.isRecycled) oriented.recycle()
        } else {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            inputStream.use { input ->
                FileOutputStream(outputFile).use { output ->
                    input.copyTo(output)
                }
            }
        }
        val fileUri = Uri.fromFile(outputFile).toString()
        CloudBitmapCache.remove(fileUri)
        fileUri
    } catch (_: Exception) {
        null
    }
}

fun savePetImageToInternalStorage(context: Context, uri: Uri): String? {
    return saveImageToInternalStorage(context, uri, prefix = "pet_profile")
}
