package com.dm.filemanager.core

import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import me.zhanghai.android.libarchive.ArchiveException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/** RAR 只能看和解压，不能生成。设了密码的 RAR 现在解不开。 */
object Rar {
    private const val LOCKED = "这个 RAR 设了密码，暂时解不开，请用其他应用打开"
    /** 分卷压缩包：不管点的是哪一卷，都从第一卷开始读 */
    fun parts(f: File): List<File> {
        val m = Regex("(?i)^(.*\\.part)(\\d+)(\\.rar)$").matchEntire(f.name) ?: run {
            // 老式分卷：x.rar、x.r00、x.r01……
            val base = f.name.substringBeforeLast('.'); val old = f.parentFile?.listFiles { x -> Regex("(?i)" + Regex.escape(base) + "\\.r\\d\\d").matches(x.name) }.orEmpty().sortedBy { it.name.lowercase() }
            return listOf(f) + old
        }
        val (a, _, z) = m.destructured
        val all = f.parentFile?.listFiles().orEmpty().mapNotNull { x -> Regex("(?i)^" + Regex.escape(a) + "(\\d+)" + Regex.escape(z) + "$").matchEntire(x.name)?.let { it.groupValues[1].toInt() to x } }.sortedBy { it.first }
        all.forEachIndexed { i, (n, _) -> if (n != i + 1) throw IOException("缺少第 ${i + 1} 卷，请把所有分卷放在同一个文件夹") }
        return all.map { it.second }.ifEmpty { listOf(f) }
    }
    private fun fail(e: ArchiveException): IOException { val m = e.message.orEmpty().lowercase()
        return IOException(if ("encrypt" in m || "passphrase" in m) LOCKED else if ("solid" in m) "这种老式 RAR 暂时解不开，请用其他应用打开" else if ("volume" in m || "truncated" in m) "压缩包不完整，可能缺少分卷或没下载完" else "压缩包已损坏或格式不支持", e) }
    private fun name(e: Long): String? = ArchiveEntry.pathnameUtf8(e) ?: ArchiveEntry.pathname(e)?.let { Search.decode(it).first }

    fun each(f: File, p: Progress, visit: (String, Boolean, Long, () -> InputStream) -> Unit) {
        val vols = parts(f)
        try {
            val a = Archive.readNew()
            try {
                Archive.setCharset(a, "UTF-8".toByteArray())
                Archive.readSupportFormatRar(a); Archive.readSupportFormatRar5(a)
                Archive.readOpenFileNames(a, vols.map { it.path.toByteArray() }.toTypedArray(), 64 * 1024)
                while (true) {
                    p.check(); val e = Archive.readNextHeader(a); if (e == 0L) break
                    val type = ArchiveEntry.filetype(e)
                    // 链接可能指到别的地方，一律跳过
                    if (ArchiveEntry.hardlinkIsSet(e) || (type != ArchiveEntry.AE_IFREG && type != ArchiveEntry.AE_IFDIR)) continue
                    val locked = ArchiveEntry.isEncrypted(e)
                    visit(name(e) ?: continue, type == ArchiveEntry.AE_IFDIR, ArchiveEntry.size(e)) { if (locked) throw IOException(LOCKED); Body(a) }
                }
                if (Archive.readHasEncryptedEntries(a) > 0 && Archive.fileCount(a) == 0) throw IOException(LOCKED)
            } finally { Archive.readFree(a) }
        } catch (e: ArchiveException) { throw fail(e) } catch (e: UnsatisfiedLinkError) { throw IOException("这台手机不支持打开 RAR") }
    }
    private class Body(val a: Long) : InputStream() {
        private val buf = ByteBuffer.allocateDirect(128 * 1024).apply { limit(0) }
        private fun fill(): Boolean { if (buf.hasRemaining()) return true; buf.clear()
            try { Archive.readData(a, buf) } catch (e: ArchiveException) { buf.limit(0); throw fail(e) }; buf.flip(); return buf.hasRemaining() }
        override fun read(): Int = if (fill()) buf.get().toInt() and 0xff else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int { if (len == 0) return 0; if (!fill()) return -1; val n = minOf(len, buf.remaining()); buf.get(b, off, n); return n }
    }
}
