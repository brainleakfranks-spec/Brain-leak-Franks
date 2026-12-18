package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ImageStorageHelper {
    private const val PHOTOS_DIR = "vegetable_photos"
    private const val MAX_DIMENSION = 900

    suspend fun savePickedPhoto(
        context: Context,
        vegetableId: Int,
        sourceUri: Uri
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }
            // Delete previous photo variants for this vegetable
            dir.listFiles()?.filter { it.name.startsWith("veg_${vegetableId}_") }?.forEach { it.delete() }

            val targetFile = File(dir, "veg_${vegetableId}_${System.currentTimeMillis()}.jpg")

            val originalBitmap = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val scaledBitmap = scaleDownIfNeeded(originalBitmap, MAX_DIMENSION)
            FileOutputStream(targetFile).use { out ->
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            if (scaledBitmap !== originalBitmap) {
                originalBitmap.recycle()
            }
            scaledBitmap.recycle()
            targetFile.absolutePath
        }.getOrNull()
    }

    suspend fun deletePhoto(path: String?) = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap

        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
