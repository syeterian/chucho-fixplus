package com.chucho.fixplus.io

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.chucho.fixplus.core.Img
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object ImageIO {
    /** 3072 px on phones with a big memory budget (e.g. S25 Ultra), else 2048. */
    fun maxSide(ctx: Context): Int {
        val am = ctx.getSystemService(android.app.ActivityManager::class.java)
        return if (am != null && am.largeMemoryClass >= 512) 3072 else 2048
    }

    fun toBitmap(img: Img): Bitmap = Bitmap.createBitmap(img.px, img.w, img.h, Bitmap.Config.ARGB_8888)

    fun toImg(bmp: Bitmap): Img {
        val b = if (bmp.config == Bitmap.Config.ARGB_8888) bmp else bmp.copy(Bitmap.Config.ARGB_8888, false)
        val img = Img(b.width, b.height)
        b.getPixels(img.px, 0, b.width, 0, 0, b.width, b.height)
        // force opaque
        for (i in img.px.indices) img.px[i] = img.px[i] or (0xFF shl 24)
        return img
    }

    /** Decode a photo, respect its EXIF rotation and cap it at MAX_SIDE. */
    fun load(ctx: Context, uri: Uri): Img {
        val MAX_SIDE = maxSide(ctx)
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not an image" }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var bmp = cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) } ?: error("Could not read the photo")
        val orientation = runCatching {
            cr.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        val big = max(bmp.width, bmp.height)
        if (big > MAX_SIDE) { val k = MAX_SIDE.toFloat() / big; m.postScale(k, k) }
        if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        return toImg(bmp)
    }

    /** Scale down for social posts: 1080 px wide (never upscales). */
    fun forSocial(img: Img): Img =
        if (img.w <= 1080) img else com.chucho.fixplus.core.resize(img, 1080, (img.h * 1080f / img.w).toInt().coerceAtLeast(1))

    /** Photos this app saved, newest first (readable without permission on Android 10+). */
    fun recentEdits(ctx: Context, limit: Int = 9): List<Uri> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val out = ArrayList<Uri>()
        runCatching {
            ctx.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID),
                MediaStore.Images.Media.RELATIVE_PATH + " LIKE ?",
                arrayOf(Environment.DIRECTORY_PICTURES + "/Chucho Fix+%"),
                MediaStore.Images.Media.DATE_ADDED + " DESC",
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    out.add(android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)))
                }
            }
        }
        return out
    }

    fun thumbnail(ctx: Context, uri: Uri, px: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ctx.contentResolver.loadThumbnail(uri, android.util.Size(px, px), null) else null
    }.getOrNull()

    /** Save as JPEG into Pictures/Chucho Fix+. Returns the new item's Uri. */
    fun saveToGallery(ctx: Context, img: Img): Uri {
        val bmp = toBitmap(img)
        val name = "ChuchoFix_${System.currentTimeMillis()}.jpg"
        val cr = ctx.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Chucho Fix+")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Could not create the file")
            cr.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            cr.update(uri, values, null, null)
            return uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Chucho Fix+")
            dir.mkdirs()
            val file = File(dir, name)
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, file.absolutePath)
            }
            return cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: Uri.fromFile(file)
        }
    }

    fun share(ctx: Context, img: Img) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "ChuchoFix_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { toBitmap(img).compress(Bitmap.CompressFormat.JPEG, 95, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Share photo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** A cache file the camera app can write a new photo into. */
    fun newCameraUri(ctx: Context): Uri {
        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "shot_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    }
}
