package com.dm.filemanager.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

/** 图片合成 PDF、压缩图片。都是生成新文件，不改原来的。 */
object Kit {
    enum class Level(val label: String, val note: String, val side: Int, val q: Int, val video: Int, val rate: Int) {
        HIGH("清晰", "看不出差别，小一些", 2560, 82, 1080, 5_000_000), MID("普通", "平时够用，小很多", 1600, 75, 720, 2_200_000), LOW("最小", "适合发送，会变模糊一点", 1080, 65, 480, 1_000_000) }
    private fun turn(f: File) = runCatching { when (ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f to false; 6 -> 90f to false; 8 -> 270f to false; 2 -> 0f to true; 4 -> 180f to true; 5 -> 90f to true; 7 -> 270f to true; else -> 0f to false } }.getOrDefault(0f to false)
    /** 按最长边缩小、转正、透明的地方变白，存成 JPEG */
    private fun jpeg(f: File, side: Int, q: Int): Triple<ByteArray, Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); if (o.outWidth <= 0) throw IOException("打不开这张图片：${f.name}")
        var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= side) s *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: throw IOException("打不开这张图片：${f.name}")
        val k = minOf(1f, side.toFloat() / maxOf(b.width, b.height)); val (deg, flip) = turn(f); val m = Matrix().apply { postScale(if (flip) -k else k, k); postRotate(deg) }
        val t = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true); val w = Bitmap.createBitmap(t.width, t.height, Bitmap.Config.ARGB_8888); Canvas(w).apply { drawColor(Color.WHITE); drawBitmap(t, 0f, 0f, null) }
        val out = ByteArrayOutputStream(); w.compress(Bitmap.CompressFormat.JPEG, q, out); val r = Triple(out.toByteArray(), w.width, w.height); if (t !== b) b.recycle(); t.recycle(); w.recycle(); return r
    }
    /** 每张图一页，A4 大小，横的图用横的纸。图片直接以 JPEG 放进去，文件不会很大。 */
    fun pdf(files: List<File>, out: File, p: Progress): File {
        try { FileOutputStream(out).buffered().use { o -> var at = 0L; val pos = ArrayList<Long>()
            fun w(b: ByteArray) { o.write(b); at += b.size }; fun w(s: String) { w(s.toByteArray(Charsets.ISO_8859_1)) } 
            fun obj(body: () -> Unit) { pos += at; w("${pos.size} 0 obj\n"); body(); w("\nendobj\n") }
            w("%PDF-1.4\n%"); w(byteArrayOf(-30, -29, -49, -45)); w("\n")
            obj { w("<< /Type /Catalog /Pages 2 0 R >>") }
            obj { w("<< /Type /Pages /Count ${files.size} /Kids [" + files.indices.joinToString(" ") { "${3 + it * 3} 0 R" } + "] >>") }
            files.forEachIndexed { i, f -> p.check(); p.say("${i + 1} / ${files.size}  ${f.name}"); val (j, iw, ih) = jpeg(f, 2200, 85); val wide = iw > ih; val pw = if (wide) 842.0 else 595.0; val ph = if (wide) 595.0 else 842.0
                val k = minOf((pw - 36) / iw, (ph - 36) / ih); val dw = iw * k; val dh = ih * k; val n = 3 + i * 3; val c = String.format(Locale.US, "q %.2f 0 0 %.2f %.2f %.2f cm /I Do Q", dw, dh, (pw - dw) / 2, (ph - dh) / 2)
                obj { w("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pw.toInt()} ${ph.toInt()}] /Resources << /XObject << /I ${n + 2} 0 R >> >> /Contents ${n + 1} 0 R >>") }
                obj { w("<< /Length ${c.length} >>\nstream\n$c\nendstream") }
                obj { w("<< /Type /XObject /Subtype /Image /Width $iw /Height $ih /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${j.size} >>\nstream\n"); w(j); w("\nendstream") } }
            val x = at; w("xref\n0 ${pos.size + 1}\n0000000000 65535 f \n"); pos.forEach { w(String.format(Locale.US, "%010d 00000 n \n", it)) }; w("trailer\n<< /Size ${pos.size + 1} /Root 1 0 R >>\nstartxref\n$x\n%%EOF\n") } }
        catch (e: Throwable) { out.delete(); throw if (e is OutOfMemoryError) IOException("图片太大，内存不够") else e }
        return out }
    private val TAGS = listOf(ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF)
    /** 压不小就返回 null，不留新文件。拍摄时间和地点会保留。 */
    fun shrink(f: File, l: Level): File? {
        val b = try { jpeg(f, l.side, l.q).first } catch (e: OutOfMemoryError) { throw IOException("图片太大，内存不够：${f.name}") }; if (b.size >= f.length() * 0.9) return null
        val t = FileOps.unique(f.parentFile!!, f.nameWithoutExtension + "_压缩.jpg")
        try { t.writeBytes(b) } catch (e: Exception) { t.delete(); throw e }
        runCatching { val a = ExifInterface(f.path); val z = ExifInterface(t.path); var any = false; TAGS.forEach { k -> a.getAttribute(k)?.let { z.setAttribute(k, it); any = true } }; if (any) z.saveAttributes() }
        t.setLastModified(f.lastModified()); return t }
    /** 视频缩到多大：短边不超过档位，不会放大；都用双数 */
    fun box(w: Int, h: Int, short: Int): Pair<Int, Int> { val k = minOf(1.0, short.toDouble() / minOf(w, h)); 
        fun e(x: Int) = (x * k / 2).toInt().coerceAtLeast(1) * 2
        return e(w) to e(h) }
}
