package com.dm.filemanager.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.sqrt

/** 照片清理：找相似、模糊的照片和旧截图、大视频。只给建议，不会自己删。 */
object Photos {
    const val BIG = 100L * 1024 * 1024; const val OLD = 30 * 86400_000L
    /** hash 是画面的明暗轮廓，sharp 越大越清楚，flat 表示几乎是纯色 */
    class Look(val hash: Long, val tone: Int, val sharp: Double, val w: Int, val h: Int, val flat: Boolean)
    class Quick(val shots: List<File>, val videos: List<File>, val photos: List<File>)
    private val SHOT = Regex("(?i)screenshot|screen_shot|截屏|截图|스크린샷")
    fun isShot(f: File) = SHOT.containsMatchIn(f.name) || SHOT.containsMatchIn(f.parentFile?.name ?: "")
    fun quick(images: List<File>, videos: List<File>, now: Long = System.currentTimeMillis()): Quick {
        val (s, ph) = images.partition(::isShot)
        return Quick(s.filter { now - it.lastModified() > OLD }.sortedBy { it.lastModified() }, videos.filter { it.length() >= BIG }.sortedByDescending { it.length() }, ph.filter { it.extension.lowercase() != "gif" && it.length() > 8_000 })
    }
    fun look(f: File): Look? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); val w = o.outWidth; val h = o.outHeight; if (w < 64 || h < 64) return null
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { var s = 1; while (maxOf(w, h) / (s * 2) >= 640) s *= 2; inSampleSize = s }) ?: return null
        return try { val k = 480f / maxOf(b.width, b.height); val g = gray(b, (b.width * k).toInt().coerceAtLeast(8), (b.height * k).toInt().coerceAtLeast(8)); val t = gray(b, 9, 8)
            var bits = 0L; for (y in 0 until 8) for (x in 0 until 8) { bits = bits shl 1; if (t.v[y * 9 + x] > t.v[y * 9 + x + 1]) bits = bits or 1 }
            val m = t.v.average(); val dev = sqrt(t.v.sumOf { (it - m) * (it - m) } / t.v.size); Look(bits, m.toInt(), sharp(g), w, h, dev < 10) } finally { b.recycle() }
    }
    private class Gray(val v: IntArray, val w: Int, val h: Int)
    private fun gray(b: Bitmap, w: Int, h: Int): Gray { var c = b
        // 一次缩小太多会漏掉像素，所以每次最多缩一半
        while (c.width / 2 > w && c.height / 2 > h) { val n = Bitmap.createScaledBitmap(c, c.width / 2, c.height / 2, true); if (c !== b) c.recycle(); c = n }
        val s = Bitmap.createScaledBitmap(c, w, h, true); val px = IntArray(w * h); s.getPixels(px, 0, w, 0, 0, w, h); if (s !== b && s !== c) s.recycle(); if (c !== b) c.recycle()
        return Gray(IntArray(px.size) { val p = px[it]; ((p shr 16 and 255) * 299 + (p shr 8 and 255) * 587 + (p and 255) * 114) / 1000 }, w, h) }
    /** 把画面分成小块，取最清楚的几块：背景虚化的人像不会被当成模糊 */
    private fun sharp(g: Gray): Double { val n = 6; val sum = DoubleArray(n * n); val sq = DoubleArray(n * n); val c = IntArray(n * n)
        for (y in 1 until g.h - 1) for (x in 1 until g.w - 1) { val i = y * g.w + x; val l = 4 * g.v[i] - g.v[i - 1] - g.v[i + 1] - g.v[i - g.w] - g.v[i + g.w]; val k = y * n / g.h * n + x * n / g.w; sum[k] += l.toDouble(); sq[k] += (l * l).toDouble(); c[k]++ }
        val v = DoubleArray(n * n) { if (c[it] == 0) 0.0 else sq[it] / c[it] - (sum[it] / c[it]).let { m -> m * m } }.sortedDescending(); return v.take(4).average() }
    const val BLUR = 45.0

    /** 分析结果存起来，下次只看新照片 */
    fun looks(files: List<File>, cache: File, p: Progress, step: (Int, Int) -> Unit): Map<File, Look> {
        fun key(f: File) = "${f.length()}|${f.lastModified()}|${f.path}"
        val old = HashMap<String, Look?>()
        runCatching { if (cache.isFile) cache.forEachLine { l -> val a = l.split('|', limit = 7); if (a.size == 7) old["${a[0]}|${a[1]}|${a[6]}"] = if (a[2] == "-") null else { val x = a[5].split(','); Look(a[2].toLong(), a[3].toInt(), a[4].toDouble(), x[0].toInt(), x[1].toInt(), x[2] == "1") } } }
        val done = AtomicInteger(); val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceIn(1, 4)); val out = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Look>>()
        fun store() = runCatching { val t = File(cache.path + ".new"); t.bufferedWriter().use { w -> files.forEach { f -> val k = key(f); val v = out[k] ?: return@forEach; if ('\n' in f.path) return@forEach; val l = v.orElse(null)
            w.write("${f.length()}|${f.lastModified()}|" + (if (l == null) "-|0|0|0" else "${l.hash}|${l.tone}|${l.sharp}|${l.w},${l.h},${if (l.flat) 1 else 0}") + "|${f.path}\n") } }; t.renameTo(cache) }
        try { files.map { f -> pool.submit(Callable { p.check(); val k = key(f); out[k] = java.util.Optional.ofNullable(if (k in old) old[k] else runCatching { look(f) }.getOrNull()); step(done.incrementAndGet(), files.size) }) }.forEach { try { it.get() } catch (e: ExecutionException) { throw e.cause ?: e } } }
        finally { pool.shutdownNow(); pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS); store() }
        return files.mapNotNull { f -> out[key(f)]?.orElse(null)?.let { f to it } }.toMap()
    }
    private fun near(a: File, x: Look, b: File, y: Look): Boolean {
        if (x.flat || y.flat || abs(x.tone - y.tone) > 24) return false
        if (abs(x.w.toDouble() / x.h - y.w.toDouble() / y.h) > 0.03) return false
        // 一小时内拍的放宽一点；隔得久的要几乎一样才算
        return java.lang.Long.bitCount(x.hash xor y.hash) <= if (abs(a.lastModified() - b.lastModified()) < 3600_000L) 9 else 3 }
    /** 每组第一张是建议留下的：先看清晰度，差不多时留尺寸大的 */
    fun similar(l: Map<File, Look>, p: Progress): List<List<File>> { val rest = l.entries.sortedBy { it.key.lastModified() }.toMutableList(); val out = ArrayList<List<File>>()
        while (rest.isNotEmpty()) { p.check(); val a = rest.removeAt(0); val g = rest.filter { near(a.key, a.value, it.key, it.value) }; if (g.isEmpty()) continue; val s = g.toSet(); rest.removeAll { it in s }
            out += (g + a).sortedWith(compareByDescending<Map.Entry<File, Look>> { it.value.w.toLong() * it.value.h }.thenByDescending { it.value.sharp }.thenByDescending { it.key.length() }).map { it.key } }
        return out.sortedByDescending { g -> g.drop(1).sumOf { it.length() } } }
    fun blurred(l: Map<File, Look>) = l.filter { !it.value.flat && it.value.sharp < BLUR }.entries.sortedBy { it.value.sharp }.map { it.key }
}
