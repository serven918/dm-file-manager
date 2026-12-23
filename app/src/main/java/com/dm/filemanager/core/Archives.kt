package com.dm.filemanager.core

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

class NeedPassword(val wrong: Boolean) : IOException(if (wrong) "密码不对" else "需要密码")

object Archives {
    data class Entry(val path: String, val dir: Boolean, val size: Long)
    private enum class T { ZIP, SEVEN, TAR, SINGLE, RAR }
    private fun type(f: File): T {
        val n = f.name.lowercase()
        return when {
            n.endsWith(".rar") -> T.RAR
            n.endsWith(".7z") -> T.SEVEN
            Regex(".*\\.(tar|tgz|tbz2|txz|tar\\.(gz|bz2|xz))$").matches(n) -> T.TAR
            Regex(".*\\.(gz|bz2|xz)$").matches(n) -> T.SINGLE
            else -> T.ZIP
        }
    }
    fun baseName(f: File) = f.name.replace(Regex("(?i)(\\.part\\d+)?\\.(tar\\.(gz|bz2|xz)|[^.]+)$"), "").ifBlank { "解压" }

    private fun zip(f: File, pw: String?): ZipFile {
        val z = ZipFile(f, pw?.toCharArray())
        // Windows 上打的老式 zip 文件名常是 GBK，这里自动识别，避免乱码
        val odd = z.fileHeaders.firstOrNull { !it.isFileNameUTF8Encoded && it.fileName.any { c -> c.code > 127 } } ?: return z
        val raw = runCatching { odd.fileName.toByteArray(charset("Cp437")) }.getOrNull()
        return ZipFile(f, pw?.toCharArray()).apply { charset = if (raw != null && Search.isUtf8(raw)) Charsets.UTF_8 else charset("GBK") }
    }
    private fun unwrap(f: File): InputStream {
        val s = f.inputStream().buffered(); val n = f.name.lowercase()
        return try { when {
            n.endsWith("gz") -> GzipCompressorInputStream(s, true)
            n.endsWith("bz2") -> BZip2CompressorInputStream(s, true)
            n.endsWith("xz") -> XZCompressorInputStream(s, true)
            else -> s
        } } catch (e: Exception) { s.close(); throw e }
    }
    private fun clean(p: String) = p.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")

    /** 逐个访问条目；open 只在需要内容时调用 */
    private fun each(f: File, pw: String?, p: Progress, visit: (Entry, () -> InputStream) -> Unit) {
        try {
            when (type(f)) {
                T.ZIP -> zip(f, pw).use { z ->
                    if (!z.isValidZipFile) throw IOException("压缩包已损坏或格式不支持")
                    z.fileHeaders.forEach { h -> p.check(); visit(Entry(clean(h.fileName), h.isDirectory, h.uncompressedSize)) {
                        if (h.isEncrypted && pw.isNullOrEmpty()) throw NeedPassword(false); z.getInputStream(h) } }
                }
                T.SEVEN -> SevenZFile.builder().setFile(f).apply { if (!pw.isNullOrEmpty()) setPassword(pw.toCharArray()) }.get().use { z ->
                    while (true) { val e = z.nextEntry ?: break; p.check(); visit(Entry(clean(e.name ?: baseName(f)), e.isDirectory, e.size)) { z.getInputStream(e) } }
                }
                T.TAR -> TarArchiveInputStream(unwrap(f), "UTF-8").use { t ->
                    while (true) { val e = t.nextEntry ?: break; p.check(); if (e.isSymbolicLink || e.isLink) continue
                        visit(Entry(clean(e.name), e.isDirectory, e.size)) { object : java.io.FilterInputStream(t) { override fun close() {} } } }
                }
                T.RAR -> Rar.each(f, p) { n, d, s, open -> visit(Entry(clean(n), d, s), open) }
                T.SINGLE -> visit(Entry(f.name.substringBeforeLast('.'), false, -1)) { unwrap(f) }
            }
        } catch (e: ZipException) {
            if (e.type == ZipException.Type.WRONG_PASSWORD) throw NeedPassword(!pw.isNullOrEmpty())
            throw IOException("压缩包已损坏或格式不支持", e)
        } catch (e: org.apache.commons.compress.PasswordRequiredException) { throw NeedPassword(false) }
        catch (e: org.tukaani.xz.CorruptedInputException) { if (type(f) == T.SEVEN && !pw.isNullOrEmpty()) throw NeedPassword(true) else throw IOException("压缩包已损坏", e) }
        // 7z 密码不对时，有时能解出乱码，到最后校验才发现
        catch (e: IOException) { if (e !is NeedPassword && !pw.isNullOrEmpty() && f.name.endsWith(".7z", true) && e.message?.contains("Checksum") == true) throw NeedPassword(true) else throw e }
    }
    fun list(f: File, pw: String?, p: Progress = Progress()): List<Entry> {
        val out = LinkedHashMap<String, Entry>()
        each(f, pw, p) { e, _ ->
            if (e.path.isEmpty()) return@each
            var i = e.path.indexOf('/')
            while (i > 0) { val d = e.path.substring(0, i); out.putIfAbsent(d, Entry(d, true, 0)); i = e.path.indexOf('/', i + 1) }
            out[e.path] = e
        }
        return out.values.toList()
    }
    /** only 为 null 时解压全部，否则只解压这些路径（含子项） */
    fun extract(f: File, dest: File, pw: String?, only: Set<String>?, p: Progress): Int {
        var n = 0; val base = dest.canonicalFile
        each(f, pw, p) { e, open ->
            if (e.path.isEmpty() || (only != null && only.none { e.path == it || e.path.startsWith("$it/") })) return@each
            val t = File(base, e.path).canonicalFile
            if (!t.path.startsWith(base.path + "/")) throw IOException("压缩包里有不安全的路径，已停止")
            if (e.dir) t.mkdirs() else {
                t.parentFile!!.mkdirs()
                try {
                    open().use { i -> t.outputStream().use { o -> val b = ByteArray(128 * 1024)
                        while (true) { val r = i.read(b); if (r < 0) break; o.write(b, 0, r); p.add(r, t.name) } } }
                } catch (x: Exception) { t.delete(); throw x }
                n++
            }
        }
        return n
    }
    fun extractToFolder(f: File, parent: File, pw: String?, p: Progress): File {
        val d = FileOps.unique(parent, baseName(f))
        if (!d.mkdirs()) throw IOException("无法创建文件夹")
        try { extract(f, d, pw, null, p) } catch (e: Exception) { FileOps.purge(d); throw e }
        return d
    }
    fun create(files: List<File>, out: File, pw: String?, p: Progress) {
        val enc = !pw.isNullOrEmpty()
        try {
            net.lingala.zip4j.io.outputstream.ZipOutputStream(out.outputStream().buffered(), if (enc) pw!!.toCharArray() else null, Charsets.UTF_8).use { z ->
                fun add(f: File, name: String) {
                    p.check()
                    if (f.path == out.path || Trash.own(f.name)) return
                    val zp = ZipParameters().apply { fileNameInZip = if (f.isDirectory) "$name/" else name; lastModifiedFileTime = f.lastModified()
                        if (enc && !f.isDirectory) { isEncryptFiles = true; encryptionMethod = EncryptionMethod.AES; aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256 } }
                    z.putNextEntry(zp)
                    if (!f.isDirectory) f.inputStream().use { i -> val b = ByteArray(128 * 1024)
                        while (true) { val n = i.read(b); if (n < 0) break; z.write(b, 0, n); p.add(n, f.name) } }
                    z.closeEntry()
                    if (f.isDirectory) f.listFiles()?.forEach { add(it, "$name/${it.name}") }
                }
                files.forEach { add(it, it.name) }
            }
        } catch (e: Exception) { out.delete(); throw e }
    }
}
