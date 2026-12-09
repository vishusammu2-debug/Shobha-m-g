package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.GeneratedImageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class GeneratedImageStorage(
    context: Context,
    private val userId: String,
) {
    private val appContext = context.applicationContext
    private val safeUid = userId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "user" }
    private val userGalleryDir = File(appContext.filesDir, "aetheron_gallery/$safeUid").apply { mkdirs() }
    private val indexFile = File(userGalleryDir, "gallery_index.json")

    suspend fun loadGallery(): List<GeneratedImageItem> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        return@withContext try {
            val raw = indexFile.readText()
            val arr = JSONArray(raw)
            val items = ArrayList<GeneratedImageItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val filePath = obj.optString("filePath")
                if (filePath.isNotBlank() && File(filePath).exists()) {
                    items.add(
                        GeneratedImageItem(
                            id = obj.getString("id"),
                            prompt = obj.getString("prompt"),
                            filePath = filePath,
                            createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                            width = obj.optInt("width", 0),
                            height = obj.optInt("height", 0),
                        )
                    )
                }
            }
            items.sortedByDescending { it.createdAtEpochMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveGeneratedBitmap(
        id: String,
        prompt: String,
        bitmap: Bitmap,
    ): GeneratedImageItem = withContext(Dispatchers.IO) {
        userGalleryDir.mkdirs()
        val imageFile = File(userGalleryDir, "aetheron_$id.png")
        FileOutputStream(imageFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val item = GeneratedImageItem(
            id = id,
            prompt = prompt,
            filePath = imageFile.absolutePath,
            createdAtEpochMs = System.currentTimeMillis(),
            width = bitmap.width,
            height = bitmap.height,
        )
        val existing = loadGallery().filterNot { it.id == item.id }
        writeIndex(listOf(item) + existing)
        item
    }

    suspend fun deleteItem(id: String): List<GeneratedImageItem> = withContext(Dispatchers.IO) {
        val current = loadGallery()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            runCatching { File(target.filePath).delete() }
        }
        val updated = current.filterNot { it.id == id }
        writeIndex(updated)
        updated
    }

    suspend fun decodeBitmap(item: GeneratedImageItem): Bitmap? = withContext(Dispatchers.IO) {
        val f = File(item.filePath)
        if (!f.exists()) return@withContext null
        BitmapFactory.decodeFile(f.absolutePath)
    }

    suspend fun saveToDeviceGallery(item: GeneratedImageItem): Result<String> = withContext(Dispatchers.IO) {
        val sourceFile = File(item.filePath)
        if (!sourceFile.exists()) {
            return@withContext Result.failure(IllegalStateException("Image file no longer exists."))
        }
        return@withContext try {
            val fileName = "Aetheron_${item.id}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AetheronAI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = appContext.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry."))
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open gallery output stream."))
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Saved to Pictures/AetheronAI/$fileName")
            } else {
                val picturesDir = appContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: userGalleryDir
                val targetDir = File(picturesDir, "AetheronAI").apply { mkdirs() }
                val dest = File(targetDir, fileName)
                sourceFile.inputStream().use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                Result.success("Saved to ${dest.absolutePath}")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createShareIntent(item: GeneratedImageItem): Intent? = withContext(Dispatchers.IO) {
        val sourceFile = File(item.filePath)
        if (!sourceFile.exists()) return@withContext null
        val shareDir = File(appContext.cacheDir, "shared_images").apply { mkdirs() }
        val shareFile = File(shareDir, "Aetheron_${item.id}.png")
        sourceFile.inputStream().use { input ->
            FileOutputStream(shareFile).use { out -> input.copyTo(out) }
        }
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            shareFile,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Created with Aetheron AI: ${item.prompt.take(120)}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(sendIntent, "Share Generated Image")
    }

    private fun writeIndex(items: List<GeneratedImageItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("prompt", item.prompt)
                    put("filePath", item.filePath)
                    put("createdAtEpochMs", item.createdAtEpochMs)
                    put("width", item.width)
                    put("height", item.height)
                }
            )
        }
        indexFile.writeText(arr.toString())
    }
}
