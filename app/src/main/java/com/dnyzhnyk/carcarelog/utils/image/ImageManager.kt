package com.dnyzhnyk.carcarelog.utils.image

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import androidx.core.graphics.scale
import kotlinx.coroutines.invoke
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream

/**
 * Utility class for image processing
 */
class ImageManager(private val contentResolver: ContentResolver) {

    /**
     * Processes an image from a URI: resizes it to fit within [maxSize] while maintaining aspect ratio and compresses it to JPEG
     * @param uri The source image URI.
     * @param maxSize Maximum width or height of the resulting image.
     * @param quality JPEG compression quality (1-100).
     * @return [ByteArray] of the processed image, or null if processing fails.
     */
    suspend fun resizeAndCompress(uri: Uri, maxSize: Int = 800, quality: Int = 80): ByteArray? = withContext(Dispatchers.IO) {

        try {
            val originalBitmap = decodeUri(uri) ?: return@withContext null

            val width = originalBitmap.width
            val height = originalBitmap.height

            val (newWidth, newHeight) = if (width > height) {
                maxSize to (maxSize * height / width)
            } else {
                (maxSize * width / height) to maxSize
            }

            val resizedBitmap = originalBitmap.scale(newWidth, newHeight)
            val outputStream = ByteArrayOutputStream()

            resizedBitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)
            val result = outputStream.toByteArray()

            originalBitmap.recycle()
            resizedBitmap.recycle()

            result
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }

    }

    /**
     * Decodes a [Uri] into a [Bitmap]
     * @param uri The URI of the image to decode
     * @return The decoded [Bitmap] or null if an error occurs
     */
    private fun decodeUri(uri: Uri): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(source)
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(contentResolver, uri)
        }
    }

}

/**
 * Compresses and uploads an image to S3
 * @param context Application context for accessing files and content resolver
 * @param uri The source image URI to be uploaded
 * @param url The target pre-signed S3 URL
 * @return 'true' if the upload is successful, 'false' otherwise
 */
suspend fun uploadPhotoToS3(context: Context, uri: Uri, url: String): Boolean = withContext(Dispatchers.IO) {

    var tempFile: File? = null

    try {
        val imageManager = ImageManager(context.contentResolver)

        val compressedBytes = imageManager.resizeAndCompress(uri, maxSize = 1024, quality = 80)
            ?: return@withContext false

        tempFile = File.createTempFile("upload", ".jpg", context.cacheDir)

        FileOutputStream(tempFile).use { output ->
            output.write(compressedBytes)
        }

        val client = OkHttpClient()
        val requestBody = tempFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
        val request = Request.Builder()
            .url(url)
            .put(requestBody)
            .build()

        val response = client.newCall(request).execute()

        response.isSuccessful
    } catch (e: Exception) {
        e.printStackTrace()
        false
    } finally {
        tempFile?.delete()
    }

}