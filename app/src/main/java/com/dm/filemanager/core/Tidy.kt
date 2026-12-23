package com.dm.filemanager.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 整理下载文件夹：只动直接放在下载里的文件，不碰里面的文件夹；每次都有记录，可以撤销。 */
object Tidy {
    private val HALF = setOf("crdownload", "part", "tmp", "temp", "download", "partial", "td", "aria2")
    class Run(val time: Long, val auto: Boolean, val moves: List<Pair<File, File>>)
    fun plan(dir: File, minAge: Long, now: Long = System.currentTimeMillis()): Map<Kind, List<File>> { val all = dir.listFiles().orEmpty(); val names = all.map { it.name.lowercase() }.toSet()
        return all.filter { f -> f.isFile && !f.name.startsWith(".") && f.extension.lowercase() !in HALF && HALF.none { "${f.name.lowercase()}.$it" in names } && Kind.of(f.name) != Kind.OTHER && now - f.lastModified() > minAge }
            .sortedBy { it.name }.groupBy { Kind.of(it.name) }.toSortedMap() }
    @Synchronized fun history(log: File): List<Run> = runCatching { JSONArray(log.readText()).let { a -> List(a.length()) { i -> val o = a.getJSONObject(i); val m = o.getJSONArray("m"); Run(o.getLong("t"), o.getBoolean("a"), List(m.length()) { k -> m.getJSONArray(k).let { File(it.getString(0)) to File(it.getString(1)) } }) } } }.getOrDefault(emptyList())
    private fun save(log: File, l: List<Run>) { val t = File(log.path + ".new"); t.writeText(JSONArray(l.take(10).map { r -> JSONObject().put("t", r.time).put("a", r.auto).put("m", JSONArray(r.moves.map { JSONArray(listOf(it.first.path, it.second.path)) })) }).toString()); t.renameTo(log) }
    @Synchronized fun run(dir: File, log: File, minAge: Long, auto: Boolean, p: Progress = Progress()): Int { val moves = ArrayList<Pair<File, File>>()
        try { plan(dir, minAge).values.flatten().forEach { f -> p.say(f.name); val t = FileOps.sortInto(f, dir); if (t != f) moves += f to t } }
        finally { if (moves.isNotEmpty()) save(log, listOf(Run(System.currentTimeMillis(), auto, moves)) + history(log)) }
        return moves.size }
    /** 放回原处；已经被移走或删掉的跳过 */
    @Synchronized fun undo(r: Run, log: File): Int { var n = 0
        r.moves.forEach { (from, to) -> if (to.isFile && to.renameTo(FileOps.unique(from.parentFile!!, from.name))) n++ }
        r.moves.mapNotNull { it.second.parentFile }.toSet().forEach { d -> if (d.list()?.isEmpty() == true) d.delete() }
        save(log, history(log).filter { it.time != r.time }); return n }
}
