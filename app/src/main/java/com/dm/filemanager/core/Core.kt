package com.dm.filemanager.core

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.text.Collator
import java.util.Locale

class Cancelled : IOException("已取消")

/** 长任务的进度与取消 */
class Progress(val cancelled: () -> Boolean = { false }, val onText: (String) -> Unit = {}) {
    private var last = 0L
    var bytes = 0L
        private set
    fun check() { if (cancelled()) throw Cancelled() }
    fun say(s: String) { check(); val n = System.currentTimeMillis(); if (n - last > 120) { last = n; onText(s) } }
    fun add(n: Int, name: String) { bytes += n; say("$name\n已处理 ${size(bytes)}") }
}

fun size(b: Long): String {
    if (b < 1024) return "$b B"
    var v = b.toDouble(); var i = -1
    while (v >= 1024 && i < 3) { v /= 1024; i++ }
    return String.format(Locale.US, if (v >= 100) "%.0f %s" else "%.1f %s", v, listOf("KB", "MB", "GB", "TB")[i])
}

enum class Kind(val label: String, val ext: Set<String>) {
    IMAGE("图片", setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif")),
    VIDEO("视频", setOf("mp4", "mkv", "webm", "mov", "3gp", "avi", "ts", "m4v", "flv")),
    AUDIO("音频", setOf("mp3", "flac", "wav", "m4a", "ogg", "aac", "opus", "amr")),
    DOC("文档", setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "epub", "rtf", "odt")),
    ARCHIVE("压缩包", setOf("zip", "7z", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "rar")),
    APK("安装包", setOf("apk", "apks", "xapk", "apkm")),
    OTHER("其他", emptySet());
    companion object {
        private val map = entries.flatMap { k -> k.ext.map { it to k } }.toMap()
        fun of(name: String) = map[name.substringAfterLast('.', "").lowercase()] ?: OTHER
    }
}
val TEXT_EXT = setOf("txt", "md", "csv", "log", "json", "xml", "html", "htm", "css", "js", "ts", "kt", "java", "py", "c", "cpp", "h",
    "sh", "ini", "conf", "cfg", "yml", "yaml", "properties", "srt", "lrc", "ass", "sql", "gradle", "bat")
fun isText(name: String) = name.substringAfterLast('.', "").lowercase().let { it in TEXT_EXT && it != "ts" }

/** 已挂载的存储（内部存储、SD 卡、U 盘） */
object Roots {
    @Volatile var list: List<File> = emptyList()
    fun inside(f: File, root: File) = f.path == root.path || f.path.startsWith(root.path.trimEnd('/') + "/")
    fun of(f: File): File? = list.filter { inside(f, it) }.maxByOrNull { it.path.length }
}

enum class SortBy(val label: String) { NAME("名称"), TIME("修改时间"), SIZE("大小"), TYPE("类型") }
enum class Conflict { KEEP_BOTH, REPLACE, SKIP }

object FileOps {
    fun list(dir: File, sort: SortBy, desc: Boolean, hidden: Boolean): List<File> {
        val all = dir.listFiles() ?: throw IOException("无法打开这个文件夹，系统不允许访问")
        return sorted(all.filter { it.name != Trash.DIR && (hidden || !it.name.startsWith(".")) }, sort, desc)
    }
    fun sorted(files: List<File>, sort: SortBy, desc: Boolean): List<File> {
        val col = Collator.getInstance(Locale.CHINA)
        val rows = files.map { Row(it, it.isDirectory, it.lastModified(), if (it.isDirectory) 0 else it.length(), col.getCollationKey(it.name)) }
        val byName = Comparator<Row> { a, b -> a.key.compareTo(b.key) }
        var c: Comparator<Row> = when (sort) {
            SortBy.NAME -> byName
            SortBy.TIME -> compareBy<Row> { it.time }.then(byName)
            SortBy.SIZE -> compareBy<Row> { it.len }.then(byName)
            SortBy.TYPE -> compareBy<Row> { it.f.extension.lowercase() }.then(byName)
        }
        if (desc) c = c.reversed()
        return rows.sortedWith(compareByDescending<Row> { it.dir }.then(c)).map { it.f }
    }
    private class Row(val f: File, val dir: Boolean, val time: Long, val len: Long, val key: java.text.CollationKey)

    fun nameError(n: String): String? = when {
        n.isBlank() -> "名称不能为空"
        n == "." || n == ".." -> "名称无效"
        n.any { it in "/\\:*?\"<>|" || it.code < 32 } -> "名称不能包含 / \\ : * ? \" < > |"
        n.toByteArray().size > 255 -> "名称太长"
        else -> null
    }
    fun unique(dir: File, name: String): File {
        var f = File(dir, name); if (!f.exists()) return f
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        var i = 1
        while (f.exists()) f = File(dir, "${name.substring(0, dot)} (${i++})${name.substring(dot)}")
        return f
    }
    fun rename(f: File, name: String): File {
        nameError(name)?.let { throw IOException(it) }
        val t = File(f.parentFile, name)
        if (t.path == f.path) return f
        if (t.exists() && !name.equals(f.name, true)) throw IOException("已经有同名的文件：$name")
        if (!f.renameTo(t)) throw IOException("重命名失败：${f.name}")
        return t
    }
    /** 按类型放进子文件夹（图片、视频、文档……）；放不进去就留在原处，绝不丢文件 */
    fun sortInto(f: File, base: File): File { val d = File(base, Kind.of(f.name).label)
        if (!d.isDirectory && !d.mkdirs()) return f
        val t = unique(d, f.name); return if (f.renameTo(t)) t else f }
    fun create(dir: File, name: String, folder: Boolean): File {
        nameError(name)?.let { throw IOException(it) }
        val t = File(dir, name)
        if (t.exists()) throw IOException("已经有同名的文件：$name")
        if (!(if (folder) t.mkdir() else t.createNewFile())) throw IOException("新建失败")
        return t
    }
    /** 彻底删除；不会跟随符号链接 */
    fun purge(f: File, p: Progress = Progress()) {
        p.say("正在删除 ${f.name}")
        if (!Files.isSymbolicLink(f.toPath())) f.listFiles()?.forEach { purge(it, p) }
        if (!f.delete() && f.exists()) throw IOException("删除失败：${f.name}")
    }
    internal fun copyTree(src: File, dst: File, p: Progress) {
        p.check()
        if (src.isDirectory) {
            if (!dst.mkdirs() && !dst.isDirectory) throw IOException("无法创建文件夹：${dst.name}")
            (src.listFiles() ?: throw IOException("无法读取：${src.name}")).forEach { copyTree(it, File(dst, it.name), p) }
        } else {
            src.inputStream().use { i -> dst.outputStream().use { o ->
                val b = ByteArray(256 * 1024)
                while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); p.add(n, src.name) }
            } }
            if (dst.length() != src.length()) throw IOException("复制不完整：${src.name}")
        }
        dst.setLastModified(src.lastModified())
    }
    fun conflicts(src: List<File>, dest: File) = src.filter { it.parentFile?.path != dest.path && File(dest, it.name).exists() }

    /** 复制或移动。被替换的旧文件进回收站；中途失败会清掉半成品，移动时源文件只在复制成功后才删除。 */
    fun transfer(src: List<File>, dest: File, move: Boolean, conflict: Conflict, p: Progress): Int {
        var done = 0
        for (s in src) {
            p.check()
            if (Roots.inside(dest, s)) throw IOException("不能把文件夹放进它自己里面：${s.name}")
            val same = s.parentFile?.path == dest.path
            if (same && move) continue
            var target = File(dest, s.name)
            val clash = target.exists()
            if (clash && !same && conflict == Conflict.SKIP) continue
            val replace = clash && !same && conflict == Conflict.REPLACE
            if (clash && !replace) target = unique(dest, s.name)
            val work = if (replace) unique(dest, ".dm-tmp-${System.nanoTime()}") else target
            if (!(move && s.renameTo(work))) {
                try { copyTree(s, work, p) } catch (e: Exception) { runCatching { purge(work) }; throw e }
                if (move) purge(s)
            }
            if (replace) {
                try { Trash.put(target) } catch (e: Exception) {
                    // 旧文件无法进回收站时保留两份，绝不直接覆盖
                    work.renameTo(unique(dest, s.name)); throw IOException("旧文件无法放进回收站，已改为两份都保留：${s.name}")
                }
                if (!work.renameTo(target)) throw IOException("替换失败，新文件在：${work.name}")
            }
            done++
        }
        return done
    }

    fun batchPlan(files: List<File>, base: String, start: Int, find: String, replace: String, numbered: Boolean): List<Pair<File, String>> {
        val width = maxOf(2, (start + files.size - 1).toString().length)
        return files.mapIndexed { i, f ->
            val ext = if (f.isDirectory || f.extension.isEmpty()) "" else "." + f.extension
            f to if (numbered) base + (start + i).toString().padStart(width, '0') + ext
            else if (find.isEmpty()) f.name else f.name.removeSuffix(ext).replace(find, replace) + ext
        }
    }
    fun batchError(plan: List<Pair<File, String>>): String? {
        plan.forEach { (_, n) -> nameError(n)?.let { return it } }
        if (plan.map { it.first.parent + "/" + it.second.lowercase() }.toSet().size != plan.size) return "改名后会出现重名"
        val old = plan.map { it.first.path.lowercase() }.toSet()
        plan.forEach { (f, n) -> val t = File(f.parentFile, n); if (t.exists() && t.path.lowercase() !in old) return "已经有同名的文件：$n" }
        return null
    }
    fun batchRename(plan: List<Pair<File, String>>): Int {
        batchError(plan)?.let { throw IOException(it) }
        val todo = plan.filter { it.first.name != it.second }
        val moved = ArrayList<Triple<File, File, File>>() // 原名, 临时名, 新名
        try {
            todo.forEachIndexed { i, (f, n) ->
                val tmp = File(f.parentFile, ".dm-ren-${System.nanoTime()}-$i")
                if (!f.renameTo(tmp)) throw IOException("重命名失败：${f.name}")
                moved += Triple(f, tmp, File(f.parentFile, n))
            }
            moved.forEach { (f, tmp, t) -> if (!tmp.renameTo(t)) throw IOException("重命名失败：${f.name}") }
        } catch (e: Exception) {
            moved.forEach { (_, tmp, t) -> if (!tmp.exists() && t.exists()) t.renameTo(tmp) }
            moved.forEach { (f, tmp, _) -> tmp.renameTo(f) }
            throw e
        }
        return todo.size
    }
}
