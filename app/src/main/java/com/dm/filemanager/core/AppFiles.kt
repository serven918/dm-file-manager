package com.dm.filemanager.core

import java.io.File
import java.io.IOException

/** 应用留在手机存储里的文件夹：查看、找可删除的文件、找卸载后的残留 */
object AppFiles {
    /** 不带应用包名、但知道属于谁的文件夹；personal 表示里面多半是用户自己保存的东西 */
    private class Known(val path: String, val personal: Boolean, vararg val pkgs: String)
    private val KNOWN = listOf(
        Known("tencent/MicroMsg", false, "com.tencent.mm"), Known("Pictures/WeiXin", true, "com.tencent.mm"), Known("Download/WeiXin", true, "com.tencent.mm"),
        Known("tencent/MobileQQ", false, "com.tencent.mobileqq"), Known("tencent/QQfile_recv", true, "com.tencent.mobileqq", "com.tencent.tim"), Known("Pictures/QQ", true, "com.tencent.mobileqq"),
        Known("alipay", false, "com.eg.android.AlipayGphone"), Known("taobao", false, "com.taobao.taobao"), Known("sina/weibo", false, "com.sina.weibo"),
        Known("BaiduNetdisk", true, "com.baidu.netdisk"), Known("netease/cloudmusic", true, "com.netease.cloudmusic"), Known("qqmusic", true, "com.tencent.qqmusic"),
        Known("UCDownloads", true, "com.UCMobile"), Known("autonavi", false, "com.autonavi.minimap"), Known("BaiduMap", false, "com.baidu.BaiduMap"),
        Known("WhatsApp", true, "com.whatsapp"), Known("Telegram", true, "org.telegram.messenger"), Known("Pictures/KakaoTalk", true, "com.kakao.talk"), Known("Download/KakaoTalk", true, "com.kakao.talk"),
        Known("Download/DM", true, "com.dm.downloader", "com.dm.download", "com.dm.browser", "com.dm.player", "com.dm.filemanager"))
    private val PUBLIC = listOf("", "Download", "Pictures", "DCIM", "Movies", "Music", "Documents")
    private val PKG = Regex("^[A-Za-z]\\w*(\\.[A-Za-z_]\\w*)+$")
    private val SYSTEM = listOf("com.android.", "com.google.android.", "com.samsung.", "com.sec.", "android.")

    /** 能打开的、属于这个应用的文件夹 */
    fun folders(roots: List<File>, pkg: String, name: String): List<File> = roots.flatMap { r ->
        listOf("Android/data/$pkg", "Android/media/$pkg", "Android/obb/$pkg", pkg).map { File(r, it) } + KNOWN.filter { pkg in it.pkgs }.map { File(r, it.path) } +
            PUBLIC.map { if (it.isEmpty()) r else File(r, it) }.flatMap { d -> d.listFiles { x -> x.isDirectory && name.length > 1 && x.name.equals(name, true) }.orEmpty().toList() }
    }.filter { it.isDirectory && it.listFiles() != null }.distinctBy { it.path.lowercase() }

    private val CACHE = setOf("cache", ".cache", "caches", "code_cache", "image_cache", "imagecache", "video_cache", "tmp", ".tmp", "temp", ".temp", ".thumbnails", "thumbnails", "thumb", ".thumb")
    private val LOGS = setOf("log", "logs", "xlog", "crash", "tombstone", "tbslog")
    /** 只看文件夹名和后缀来判断，所以只把缓存、日志标为可放心删除 */
    fun suggest(dirs: List<File>, p: Progress): List<Search.Junk> {
        val cache = ArrayList<File>(); val log = ArrayList<File>(); val apk = ArrayList<File>(); val big = ArrayList<File>(); val seen = HashSet<String>()
        dirs.forEach { d -> Search.walk(d, p) { f ->
            if (!seen.add(f.path)) return@walk
            val seg = f.parentFile!!.path.removePrefix(d.path).lowercase().split('/').filter { it.isNotEmpty() }; val e = f.extension.lowercase()
            when {
                seg.any { it in CACHE } || e == "tmp" || e == "temp" -> cache += f
                seg.any { it in LOGS } || e == "log" || e == "xlog" -> log += f
                e == "apk" -> apk += f
                f.length() >= 20L * 1024 * 1024 -> big += f
            }
        } }
        fun l(x: List<File>) = x.sortedByDescending { it.length() }
        return listOf(Search.Junk("缓存", "可以删除，应用需要时会重新生成", l(cache), true), Search.Junk("日志", "可以删除，只是运行记录", l(log), true),
            Search.Junk("安装包", "装好以后通常用不到", l(apk), false), Search.Junk("大文件", "超过 20 MB，可能是你保存的，先看清楚", l(big), false)).filter { it.files.isNotEmpty() }
    }

    /** installed 必须是完整的已安装列表；列表不可信时直接报错，避免把正在用的应用当成残留 */
    fun residue(roots: List<File>, installed: Set<String>, self: String, p: Progress): List<Search.Junk> {
        if (self !in installed || installed.size < 5) throw IOException("读不到已安装的应用，为了安全先不扫描")
        val low = installed.map { it.lowercase() }.toSet()
        fun gone(d: File) = d.isDirectory && PKG.matches(d.name) && d.name.lowercase() !in low && SYSTEM.none { d.name.startsWith(it, true) }
        val safe = LinkedHashSet<File>(); val care = LinkedHashSet<File>()
        roots.forEach { r ->
            listOf("Android/data", "Android/obb").forEach { File(r, it).listFiles().orEmpty().filter(::gone).forEach { d -> safe += d } }
            r.listFiles().orEmpty().filter { gone(it) && it.name.count { c -> c == '.' } >= 2 }.forEach { safe += it }
            File(r, "Android/media").listFiles().orEmpty().filter(::gone).forEach { care += it }
            KNOWN.filter { k -> k.pkgs.none { it.lowercase() in low } }.forEach { k -> val d = File(r, k.path); if (d.isDirectory) (if (k.personal) care else safe) += d }
        }
        val sizes = (safe + care).associateWith { d -> var n = 0L; Search.walk(d, p) { n += it.length() }; n }
        fun l(x: Set<File>) = x.sortedByDescending { sizes[it] }
        return listOf(Search.Junk("应用残留", "应用已经卸载，这些文件夹没用了", l(safe), true, sizes), Search.Junk("可能有你的文件", "应用已经卸载，但里面可能有照片、聊天文件或下载，先点开看看", l(care), false, sizes)).filter { it.files.isNotEmpty() }
    }
}
