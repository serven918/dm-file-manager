package com.dm.filemanager.core

import java.io.File
import java.security.MessageDigest

object Search {
    /** 遍历文件；跳过回收站 */
    fun walk(root: File, p: Progress, hidden: Boolean = true, onDir: (File) -> Unit = {}, visit: (File) -> Unit) {
        val stack = ArrayDeque<File>().apply { add(root) }
        while (stack.isNotEmpty()) {
            val d = stack.removeLast(); p.say("正在扫描 ${d.name}")
            if (d != root) onDir(d)
            for (f in d.listFiles() ?: continue) {
                if (f.name == Trash.DIR || (!hidden && f.name.startsWith("."))) continue
                if (f.isDirectory) stack.add(f) else visit(f)
            }
        }
    }
    const val MAX_TEXT = 5L * 1024 * 1024
    fun find(roots: List<File>, name: String, kind: Kind?, content: String, p: Progress, hit: (File) -> Unit) {
        roots.forEach { r ->
            val dirs = kind == null && content.isEmpty() && name.isNotEmpty()
            walk(r, p, onDir = { if (dirs && it.name.contains(name, true)) hit(it) }) { f ->
                if ((name.isEmpty() || f.name.contains(name, true)) && (kind == null || Kind.of(f.name) == kind) &&
                    (content.isEmpty() || contains(f, content))) hit(f)
            }
        }
    }
    private fun contains(f: File, s: String): Boolean =
        isText(f.name) && f.length() in 1..MAX_TEXT && runCatching { decode(f.readBytes()).first.contains(s, true) }.getOrDefault(false)

    /** 自动识别 UTF-8 / UTF-16 / GBK */
    fun decode(b: ByteArray): Pair<String, java.nio.charset.Charset> {
        if (b.size >= 2 && ((b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) || (b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte())))
            return String(b, Charsets.UTF_16) to Charsets.UTF_16
        val cs = if (isUtf8(b)) Charsets.UTF_8 else charset("GB18030")
        return String(b, cs) to cs
    }
    fun isUtf8(b: ByteArray) = runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)); true }.getOrDefault(false)

    /** 先比大小，再比完整内容的 SHA-256 */
    fun duplicates(roots: List<File>, p: Progress): List<List<File>> {
        val bySize = HashMap<Long, MutableList<File>>()
        roots.forEach { r -> walk(r, p, hidden = false) { f -> val n = f.length(); if (n > 0) bySize.getOrPut(n) { ArrayList() }.add(f) } }
        return bySize.values.filter { it.size > 1 }.flatMap { g ->
            g.mapNotNull { f -> try { hash(f, p) to f } catch (e: Cancelled) { throw e } catch (e: Exception) { null } }
                .groupBy({ it.first }, { it.second }).values.filter { it.size > 1 }.map { x -> x.sortedBy { it.lastModified() } }
        }.sortedByDescending { it[0].length() * (it.size - 1) }
    }
    private fun hash(f: File, p: Progress): String {
        val md = MessageDigest.getInstance("SHA-256"); val b = ByteArray(256 * 1024)
        f.inputStream().use { while (true) { val n = it.read(b); if (n < 0) break; md.update(b, 0, n); p.say("正在比对 ${f.name}") } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    class Space(val kinds: Map<Kind, Long>, val folders: List<Pair<File, Long>>, val big: List<File>)
    fun space(root: File, p: Progress): Space {
        val kinds = HashMap<Kind, Long>(); val top = HashMap<File, Long>()
        val big = java.util.PriorityQueue<Pair<Long, File>>(compareBy { it.first })
        walk(root, p) { f ->
            val n = f.length(); kinds.merge(Kind.of(f.name), n, Long::plus)
            val rel = f.path.removePrefix(root.path).trimStart('/')
            if ('/' in rel) top.merge(File(root, rel.substringBefore('/')), n, Long::plus)
            big.add(n to f); if (big.size > 50) big.poll()
        }
        return Space(kinds, top.toList().sortedByDescending { it.second }, big.sortedByDescending { it.first }.map { it.second })
    }

    class Junk(val label: String, val note: String, val files: List<File>, val safe: Boolean, val sizes: Map<File, Long> = emptyMap(), val emptyOnly: Boolean = false, val keep: Boolean = false) {
        fun size(f: File) = sizes[f] ?: if (f.isDirectory) 0L else f.length()
        val bytes = files.sumOf { size(it) }
    }
    fun junk(roots: List<File>, p: Progress, now: Long = System.currentTimeMillis()): List<Junk> {
        val tmp = ArrayList<File>(); val log = ArrayList<File>(); val thumb = ArrayList<File>(); val apk = ArrayList<File>(); val empty = ArrayList<File>()
        val day = now - 86400_000L
        roots.forEach { r ->
            walk(r, p, onDir = { d ->
                // 只清理空文件夹；Android 目录和第一层的系统文件夹不动
                if (d.parentFile != r && !Roots.inside(d, File(r, "Android")) && d.list()?.isEmpty() == true) empty += d
            }) { f ->
                val e = f.extension.lowercase()
                when {
                    f.parentFile?.name == ".thumbnails" -> thumb += f
                    e in setOf("tmp", "temp", "crdownload", "part") && f.lastModified() < day -> tmp += f
                    e == "log" && f.lastModified() < day -> log += f
                    e == "apk" -> apk += f
                }
            }
        }
        return listOf(Junk("临时文件", "一天前的临时文件和没下完的下载", tmp, true), Junk("缩略图缓存", "需要时系统会重新生成", thumb, true),
            Junk("空文件夹", "里面什么都没有", empty, true, emptyOnly = true), Junk("日志文件", "应用留下的运行记录", log, false),
            Junk("安装包", "装完应用后通常不再需要", apk, false)).filter { it.files.isNotEmpty() }
    }
}
