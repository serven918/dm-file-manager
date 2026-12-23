package com.dm.filemanager.ui

import android.content.Context
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.Options
import com.dm.filemanager.core.Kind
import com.dm.filemanager.core.Roots
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okio.Path.Companion.toOkioPath
import java.io.File

/** 列表里的小图。大照片和视频第一次生成小图存起来，下次直接用，翻回来不用重新解码 */
class ThumbOf(val f: File) { override fun equals(other: Any?) = other is ThumbOf && other.f == f; override fun hashCode() = f.hashCode() }
object ThumbCache {
    private const val MAX = 200L * 1024 * 1024
    private val gate = Semaphore(4)
    private fun dir(c: Context) = File(c.cacheDir, "thumbs")
    private fun at(c: Context, f: File) = File(dir(c), java.security.MessageDigest.getInstance("SHA-1").digest("${f.path}|${f.length()}|${f.lastModified()}".toByteArray()).joinToString("") { "%02x".format(it) })
    /** 放进私密文件夹之前调用，不留下小图 */
    fun forget(c: Context, f: File) { at(c, f).delete() }
    /** 太多时删掉最旧的一半 */
    fun trim(c: Context) { val l = dir(c).listFiles().orEmpty(); if (l.sumOf { it.length() } > MAX) l.sortedBy { it.lastModified() }.take(l.size / 2).forEach { it.delete() } }
    /** 返回小图文件；不需要或做不出来时返回 null，用原图 */
    suspend fun get(c: Context, f: File): File? { val video = Kind.of(f.name) == Kind.VIDEO
        if (Roots.inside(f, c.cacheDir) || (!video && f.length() < 300_000)) return null // 私密文件临时解开的不能留小图
        val t = at(c, f); if (t.isFile) return t
        return gate.withPermit { if (t.isFile) t else Thumb.small(f)?.let { b -> dir(c).mkdirs(); val n = File(t.path + "." + System.nanoTime()); try { n.writeBytes(b); if (n.renameTo(t)) t else null } finally { n.delete() } } } }
    class Load(private val t: ThumbOf, private val c: Context) : Fetcher { override suspend fun fetch(): FetchResult { val s = get(c, t.f); val f = s ?: t.f
        return SourceResult(ImageSource(f.toOkioPath()), if (s != null) "image/jpeg" else if (Kind.of(f.name) == Kind.VIDEO) "video/mp4" else null, DataSource.DISK) } }
    class Factory : Fetcher.Factory<ThumbOf> { override fun create(data: ThumbOf, options: Options, imageLoader: ImageLoader): Fetcher = Load(data, options.context) }
    class Key : Keyer<ThumbOf> { override fun key(data: ThumbOf, options: Options) = "t:${data.f.path}:${data.f.lastModified()}" }
}
