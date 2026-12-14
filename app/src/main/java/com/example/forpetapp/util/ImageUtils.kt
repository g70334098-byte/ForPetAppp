package com.example.forpetapp.util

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
import com.example.forpetapp.data.firebase.FirebaseSyncManager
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
                    conn.inputStream.use { stream ->
                        BitmapFactory.decodeStream(stream)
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

fun savePetImageToInternalStorage(context: Context, uri: Uri): String? {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val outputFile = File(context.filesDir, "saved_pet_profile.jpg")
        val outputStream = FileOutputStream(outputFile)
        inputStream.use { input ->
            outputStream.use { output ->
                input.copyTo(output)
            }
        }
        Uri.fromFile(outputFile).toString()
    } catch (_: Exception) {
        uri.toString()
    }
}
