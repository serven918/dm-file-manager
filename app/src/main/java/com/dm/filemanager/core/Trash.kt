package com.dm.filemanager.core

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

/** 每个存储各有一个隐藏的回收站，放进去只是改路径，所以很快。 */
object Trash {
    const val DIR = ".DMTrash"
    /** 回收站和私密文件夹：浏览、搜索、清理、压缩、电脑连接都不碰 */
    fun own(name: String) = name == DIR || name == Vault.DIR
    data class Item(val id: String, val file: File, val origin: File, val time: Long)

    fun put(f: File) {
        val root = Roots.of(f) ?: throw IOException("找不到所在的存储：${f.name}")
        if (f.path == root.path) throw IOException("不能删除整个存储")
        if (Roots.inside(f, File(root, DIR))) throw IOException("文件已经在回收站里")
        if (Roots.inside(f, File(root, Vault.DIR))) throw IOException("请在私密文件夹里删除")
        if (!f.exists()) throw IOException("文件不存在：${f.name}")
        val box = File(root, "$DIR/${UUID.randomUUID()}")
        if (!box.mkdirs()) throw IOException("无法使用回收站（这个存储可能是只读的）")
        File(root, "$DIR/.nomedia").createNewFile()
        // 先写来源记录再移动，中途断电也能找回
        File(box, "info.json").writeText(JSONObject().put("path", f.path).put("time", System.currentTimeMillis()).toString())
        val data = File(box, "data").apply { mkdir() }
        val to = File(data, f.name)
        if (!f.renameTo(to)) {
            // 有些文件夹（例如 Android/media）不能直接移动：先完整复制，再删原来的
            try { FileOps.copyTree(f, to, Progress()) } catch (e: Exception) { runCatching { FileOps.purge(box) }; throw IOException("删除失败：${f.name}") }
            FileOps.purge(f)
        }
    }
    fun list(): List<Item> = Roots.list.flatMap { r ->
        File(r, DIR).listFiles { x -> x.isDirectory }.orEmpty().mapNotNull { b ->
            runCatching {
                val j = JSONObject(File(b, "info.json").readText())
                Item(b.name, File(b, "data").listFiles()!!.first(), File(j.getString("path")), j.getLong("time"))
            }.getOrNull()
        }
    }.sortedByDescending { it.time }

    fun restore(i: Item): File {
        val dir = i.origin.parentFile!!
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("无法还原到原来的位置")
        val t = FileOps.unique(dir, i.origin.name)
        if (!i.file.renameTo(t)) throw IOException("还原失败：${i.origin.name}")
        FileOps.purge(i.file.parentFile!!.parentFile!!)
        return t
    }
    fun purge(i: Item, p: Progress = Progress()) = FileOps.purge(i.file.parentFile!!.parentFile!!, p)
}
