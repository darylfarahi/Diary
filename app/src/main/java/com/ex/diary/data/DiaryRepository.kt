package com.ex.diary.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.crypto.SecretKey

class DiaryRepository(private val context: Context) {
    private val entriesDir = File(context.filesDir, "entries").apply { mkdirs() }
    private val imagesDir = File(context.filesDir, "images").apply { mkdirs() }

    fun list(key: SecretKey): List<DiaryEntry> {
        val files = entriesDir.listFiles { file -> file.extension == "entry" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { parseEntry(decryptText(key, file)) }.getOrNull()
        }.sortedByDescending { it.updatedAt }
    }

    fun save(key: SecretKey, entry: DiaryEntry) {
        val file = File(entriesDir, "${entry.id}.entry")
        writeAtomic(file, DiaryCrypto.encrypt(key, entry.toJson().toByteArray(Charsets.UTF_8)))
    }

    fun deleteEntry(key: SecretKey, entryId: String) {
        val file = File(entriesDir, "$entryId.entry")
        val images = if (file.exists()) {
            runCatching { parseEntry(decryptText(key, file)).imageNames() }.getOrDefault(emptySet())
        } else {
            emptySet()
        }
        file.delete()
        deleteImages(images)
    }

    fun deleteImages(fileNames: Set<String>) {
        fileNames.forEach { name ->
            if (name.isNotBlank()) {
                File(imagesDir, name).delete()
            }
        }
    }

    fun importImage(key: SecretKey, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Gambar tidak bisa dibaca")
        val jpeg = compressPhoto(bytes, maxSide = 1600)
        val fileName = "${UUID.randomUUID()}.img"
        writeAtomic(File(imagesDir, fileName), DiaryCrypto.encrypt(key, jpeg))
        return fileName
    }

    fun loadImage(key: SecretKey, fileName: String, maxSide: Int): Bitmap? {
        val file = File(imagesDir, fileName)
        if (!file.exists()) return null
        val jpeg = DiaryCrypto.decrypt(key, file.readBytes())
        return decodeSampled(jpeg, maxSide)
    }

    private fun decryptText(key: SecretKey, file: File): String {
        return DiaryCrypto.decrypt(key, file.readBytes()).toString(Charsets.UTF_8)
    }

    private fun writeAtomic(destination: File, bytes: ByteArray) {
        val temporary = File(destination.parentFile, "${destination.name}.tmp")
        temporary.writeBytes(bytes)
        if (destination.exists() && !destination.delete()) {
            temporary.delete()
            throw IOException("Gagal mengganti ${destination.name}")
        }
        if (!temporary.renameTo(destination)) {
            destination.writeBytes(temporary.readBytes())
            temporary.delete()
        }
    }

    private fun DiaryEntry.toJson(): String {
        val blocksJson = JSONArray()
        blocks.forEach { block ->
            when (block) {
                is DiaryBlock.Text -> {
                    val spans = JSONArray()
                    block.spans.forEach { span ->
                        spans.put(
                            JSONObject()
                                .put("start", span.start)
                                .put("end", span.end)
                                .put("bold", span.bold)
                                .put("italic", span.italic)
                                .put("underline", span.underline),
                        )
                    }
                    blocksJson.put(
                        JSONObject()
                            .put("type", "text")
                            .put("text", block.text)
                            .put("spans", spans),
                    )
                }

                is DiaryBlock.Image -> {
                    blocksJson.put(
                        JSONObject()
                            .put("type", "image")
                            .put("fileName", block.fileName),
                    )
                }
            }
        }
        return JSONObject()
            .put("id", id)
            .put("title", title)
            .put("createdAt", createdAt)
            .put("updatedAt", updatedAt)
            .put("blocks", blocksJson)
            .toString()
    }

    private fun parseEntry(json: String): DiaryEntry {
        val obj = JSONObject(json)
        val blocksJson = obj.optJSONArray("blocks") ?: JSONArray()
        val blocks = buildList {
            for (index in 0 until blocksJson.length()) {
                val block = blocksJson.getJSONObject(index)
                when (block.optString("type")) {
                    "text" -> {
                        val text = block.optString("text")
                        val spansJson = block.optJSONArray("spans") ?: JSONArray()
                        val spans = buildList {
                            for (spanIndex in 0 until spansJson.length()) {
                                val span = spansJson.getJSONObject(spanIndex)
                                add(
                                    TextSpan(
                                        start = span.optInt("start"),
                                        end = span.optInt("end"),
                                        bold = span.optBoolean("bold"),
                                        italic = span.optBoolean("italic"),
                                        underline = span.optBoolean("underline"),
                                    ),
                                )
                            }
                        }
                        add(DiaryBlock.Text(text, RichText.normalize(text.length, spans)))
                    }

                    "image" -> {
                        val fileName = block.optString("fileName")
                        if (fileName.isNotBlank()) add(DiaryBlock.Image(fileName))
                    }
                }
            }
        }
        return DiaryEntry(
            id = obj.getString("id"),
            title = obj.optString("title"),
            createdAt = obj.optLong("createdAt"),
            updatedAt = obj.optLong("updatedAt"),
            blocks = blocks,
        )
    }

    private fun compressPhoto(bytes: ByteArray, maxSide: Int): ByteArray {
        val orientation = ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_UNDEFINED,
        )
        val decoded = decodeSampled(bytes, maxSide * 2) ?: throw IOException("Gambar tidak bisa dibaca")
        val rotated = rotate(decoded, orientationDegrees(orientation))
        val scaled = scaleDown(rotated, maxSide)
        return try {
            val output = ByteArrayOutputStream()
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, 85, output)) {
                throw IOException("Gambar gagal dikompres")
            }
            output.toByteArray()
        } finally {
            scaled.recycle()
        }
    }

    private fun decodeSampled(bytes: ByteArray, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, maxSide)
        repeat(4) {
            try {
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            } catch (_: OutOfMemoryError) {
                sample *= 2
            }
        }
        return null
    }

    private fun calculateSampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        while (width / sample > maxSide * 2 || height / sample > maxSide * 2) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxSide) return bitmap
        val scale = maxSide.toFloat() / largest.toFloat()
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = bitmap.scale(width, height)
        if (scaled != bitmap) bitmap.recycle()
        return scaled
    }

    private fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    private fun orientationDegrees(orientation: Int): Int = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }
}
