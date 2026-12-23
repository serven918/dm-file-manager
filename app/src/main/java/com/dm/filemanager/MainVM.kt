package com.dm.filemanager

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dm.filemanager.core.*
import kotlinx.coroutines.*
import org.json.JSONArray
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data object Browser : Screen
    data class Find(val kind: Kind?, val dir: File?, val task: String? = null) : Screen
    data object Duplicates : Screen
    data object Space : Screen
    data object Junk : Screen
    data object Apps : Screen
    data object Trash : Screen
    data object Pc : Screen
    data object About : Screen
    data object MyApps : Screen
    data class Help(val page: String) : Screen
    data object Quick : Screen
    data object Recent : Screen
    data object Marks : Screen
    data object Vault : Screen
    data object Photos : Screen
    data object Tidy : Screen
    data object Kit : Screen
    data object Backup : Screen
    data object Settings : Screen
    data class Locked(val path: String, val name: String) : Screen
    data object AppDirs : Screen
    data class AppDir(val pkg: String, val name: String) : Screen
    data class Zip(val file: File) : Screen
    data class Images(val files: List<File>, val index: Int) : Screen
    data class Media(val file: File) : Screen
    data class Text(val file: File) : Screen
    data class Pdf(val file: File) : Screen
}

/** 更新进行到哪一步 */
enum class Up { IDLE, CHECKING, LATEST, FOUND, LOADING, READY, FAIL, BROKEN }

class Tab(start: File) {
    var dir by mutableStateOf(start)
    var files by mutableStateOf<List<File>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(true)
    val selected = mutableStateListOf<File>()
    /** 从应用文件夹进来时显示隐藏文件 */
    var all by mutableStateOf(false)
    /** 打开文件夹后滚到这个文件并标出来 */
    var focus by mutableStateOf<File?>(null)
    /** 每个文件夹看到哪里、里面有什么：返回时回到进去之前的样子 */
    val spots = HashMap<String, Pair<Int, Int>>(); val seen = HashMap<String, List<File>>()
}
class Pane { val tabs = mutableStateListOf<Tab>(); var index by mutableIntStateOf(0); val tab get() = tabs[index.coerceIn(tabs.indices)] }
class Job2(val title: String) { var text by mutableStateOf(""); @Volatile var cancelled = false }
class Clip(val files: List<File>, val move: Boolean)

class MainVM(app: Application) : AndroidViewModel(app) {
    private val sp = app.getSharedPreferences("dm", Context.MODE_PRIVATE)
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val panes = listOf(Pane(), Pane())
    var active by mutableIntStateOf(0)
    var dual by mutableStateOf(sp.getBoolean("dual", false)); private set
    var grid by mutableStateOf(sp.getBoolean("grid", false)); private set
    var hidden by mutableStateOf(sp.getBoolean("hidden", false)); private set
    var sort by mutableStateOf(SortBy.entries[sp.getInt("sort", 0)]); private set
    var desc by mutableStateOf(sp.getBoolean("desc", false)); private set
    val marks = mutableStateListOf<File>()
    var granted by mutableStateOf(false)
    var roots by mutableStateOf<List<Pair<String, File>>>(emptyList())
    var quickFiles by mutableStateOf<List<File>>(emptyList())
    var clip by mutableStateOf<Clip?>(null)
    var job by mutableStateOf<Job2?>(null); private set
    var message by mutableStateOf<String?>(null)
    /** 文件有变化时加一，各页面据此重新读取 */
    var version by mutableIntStateOf(0)
    var recent by mutableStateOf<List<File>>(emptyList()); private set
    /** 只在这次打开期间显示，关掉软件再开就重新隐藏 */
    var gateShown by mutableStateOf(false); private set
    var betaOn by mutableStateOf(sp.getBoolean("upBeta", false).also { Update.beta = it }); private set
    private var gateFails = 0; private var gateUntil = 0L
    fun tryGate(pin: String): String? {
        val now = System.currentTimeMillis(); if (now < gateUntil) return "输错次数太多，请 ${(gateUntil - now) / 1000 + 1} 秒后再试"
        if (!Update.gate(pin)) { if (++gateFails >= 5) { gateFails = 0; gateUntil = now + 60_000 }; return "密码不对" }
        gateFails = 0; gateShown = true; return null
    }
    fun switchBeta(on: Boolean) { betaOn = on; Update.beta = on; upJob?.cancel(); update = null; up = Up.IDLE; save { putBoolean("upBeta", on) }; checkUpdate() }
    private fun loadRecent() = viewModelScope.launch { recent = withContext(Dispatchers.IO) { runCatching { queryRecent(200) }.getOrDefault(emptyList()) } }
    private fun queryRecent(n: Int): List<File> {
        if (testRoots != null) { val l = ArrayList<File>(); roots.forEach { Search.walk(it.second, Progress(), false) { f -> if (Kind.of(f.name) != Kind.OTHER && "/Android/" !in f.path) l += f } }; return l.sortedByDescending { it.lastModified() }.take(n) }
        val out = ArrayList<File>(); val col = android.provider.MediaStore.Files.FileColumns.DATA
        getApplication<Application>().contentResolver.query(android.provider.MediaStore.Files.getContentUri("external"), arrayOf(col), null, null, android.provider.MediaStore.Files.FileColumns.DATE_MODIFIED + " DESC")?.use { c ->
            while (c.moveToNext() && out.size < n) { val f = File(c.getString(0) ?: continue)
                if ("/." !in f.path && "/Android/" !in f.path && Kind.of(f.name) != Kind.OTHER && f.isFile) out += f } }
        return out
    }
    /** 系统已经记好的文件清单，马上能拿到；可能缺少刚放进来的，所以后面还要完整扫一遍 */
    fun index(k: Kind): List<File> = if (testRoots != null) emptyList() else runCatching { val out = ArrayList<File>(); val fc = android.provider.MediaStore.Files.FileColumns.DATA
        getApplication<Application>().contentResolver.query(android.provider.MediaStore.Files.getContentUri("external"), arrayOf(fc), k.ext.joinToString(" OR ") { "$fc LIKE ?" }, k.ext.map { "%.$it" }.toTypedArray(), android.provider.MediaStore.Files.FileColumns.DATE_MODIFIED + " DESC")?.use { c ->
            while (c.moveToNext()) { val f = File(c.getString(0) ?: continue); if (Kind.of(f.name) == k && Roots.of(f) != null && f.path.split('/').none(Trash::own) && f.isFile) out += f } }
        out }.getOrDefault(emptyList())
    /** 批量删除：放进回收站，或彻底删除 */
    fun erase(l: List<File>, forever: Boolean, emptyOnly: Set<File> = emptySet(), done: () -> Unit = {}) = run(if (forever) "正在彻底删除" else "正在删除", done = { r: Pair<Int, String?> -> drop(l)
        message = (if (forever) "已彻底删除 ${r.first} 项" else "已把 ${r.first} 项放进回收站") + (r.second?.let { "，有的没删掉：$it" } ?: ""); done() }) { p ->
        var n = 0; var err: String? = null
        l.forEach { f -> p.say(f.name)
            try { if (f in emptyOnly) { if (f.delete()) n++ } else if (f.exists()) { if (forever) FileOps.purge(f, p) else Trash.put(f); n++ } } catch (e: Cancelled) { throw e } catch (e: Exception) { err = e.message } }
        n to err }
    var update by mutableStateOf<Update.Info?>(null); internal set
    var up by mutableStateOf(Up.IDLE); internal set
    var upPart by mutableFloatStateOf(0f); internal set
    /** 弹出更新提示 */
    var askUp by mutableStateOf(false)
    var autoUp by mutableStateOf(sp.getBoolean("autoUp", true)); private set
    private var upFile: File? = null; private var upAt = 0L; private var upJob: kotlinx.coroutines.Job? = null
    fun switchAuto(on: Boolean) { autoUp = on; save { putBoolean("autoUp", on) }; if (on && up == Up.FOUND && onWifi()) download() }
    private fun onWifi() = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)?.let { it.activeNetwork != null && !it.isActiveNetworkMetered } == true
    /** 每次打开都检查；放在后台超过 10 分钟再回来，也算重新打开 */
    private var leftAt = 0L
    fun left() { leaveVault(); leftAt = System.currentTimeMillis() }
    fun autoCheck() { val now = System.currentTimeMillis(); val again = upAt == 0L || (leftAt > upAt - 1 && now - leftAt > 10 * 60_000L); leftAt = Long.MAX_VALUE
        if (testRoots != null || !again) return
        if (update != null && up in setOf(Up.READY, Up.LOADING)) { snooze = false; askUp = true } else checkUpdate(false) }
    fun checkUpdate(byHand: Boolean = true) { if (up == Up.CHECKING || up == Up.LOADING) return
        upAt = System.currentTimeMillis(); up = Up.CHECKING; snooze = false
        upJob = viewModelScope.launch { val r = withContext(Dispatchers.IO) { runCatching { Update.check(BuildConfig.VERSION_NAME) } }
            val x = r.getOrNull(); if (x == null) { up = Up.FAIL; return@launch }
            if (!x.newer) { update = null; up = Up.LATEST; withContext(Dispatchers.IO) { upDir().deleteRecursively() }; return@launch }
            // 一查到就弹窗，不等下载完；连着 Wi-Fi 时边弹边下载
            update = x; up = Up.FOUND; askUp = true; if (autoUp && onWifi()) download() } }
    private fun upDir() = File(getApplication<Application>().cacheDir, "update")
    /** 只认同一个软件、版本更新的安装包；签名由系统安装时再核对 */
    private fun good(f: File) = f.isFile && getApplication<Application>().packageManager.getPackageArchiveInfo(f.path, 0)?.let { it.packageName == BuildConfig.APPLICATION_ID && Update.cmp(it.versionName ?: "", BuildConfig.VERSION_NAME) > 0 } == true
    fun download() { val x = update ?: return; if (up == Up.LOADING) return; up = Up.LOADING; upPart = 0f
        upJob = viewModelScope.launch { val me = coroutineContext; val f = File(upDir(), "DM-files-${x.latest}.apk")
            val r = withContext(Dispatchers.IO) { runCatching { if (!good(f)) { upDir().deleteRecursively(); Update.fetch(x.url, f, { !me.isActive }) { p -> upPart = p }; if (!good(f)) { f.delete(); throw java.io.IOException("安装包不对") } }; f } }
            if (r.isSuccess) { upFile = f; up = Up.READY; if (!snooze) askUp = true } else { r.exceptionOrNull()?.let { Log.add("下载更新", it) }; up = Up.BROKEN } } }
    /** 点了“以后再说”：这次不再弹，下次打开软件再提醒 */
    private var snooze = false
    fun later() { askUp = false; snooze = true }
    fun install(c: Context) { val f = upFile?.takeIf { it.isFile }; if (f == null) { up = Up.FOUND; download(); return }
        try { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(com.dm.filemanager.ui.uriOf(c, f), "application/vnd.android.package-archive").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (e: Exception) { Log.add("打开安装", e); message = "打不开安装页面，请到 GitHub 下载" } }

    private fun readMarks() { runCatching { JSONArray(sp.getString("marks", "[]")).let { a -> repeat(a.length()) { i -> marks += File(a.getString(i)) } } } }
    init { readMarks() }

    fun checkAccess() {
        val c = getApplication<Application>()
        granted = testRoots != null || if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val main = Environment.getExternalStorageDirectory()
        roots = testRoots ?: (listOf("内部存储" to main) + if (Build.VERSION.SDK_INT >= 30)
            c.getSystemService(StorageManager::class.java).storageVolumes.filter { !it.isPrimary && it.state == Environment.MEDIA_MOUNTED }
                .mapNotNull { v -> v.directory?.let { v.getDescription(c) to it } }
        else c.getExternalFilesDirs(null).filterNotNull().map { File(it.path.substringBefore("/Android/")) }.filter { it != main }.map { "存储卡 ${it.name}" to it })
        Roots.list = roots.map { it.second }
        if (testRoots == null) com.dm.filemanager.web.Quick.start(c, File(main, "Download/DM"))
        panes.forEach { p ->
            p.tabs.removeAll { t -> Roots.of(t.dir) == null } // 拔掉的卡
            if (p.tabs.isEmpty()) { p.tabs += Tab(roots[0].second); p.index = 0 }
        }
        refresh()
    }
    fun refresh() { version++; loadRecent(); panes.forEachIndexed { i, p -> if (i == 0 || dual) p.tabs.forEach(::load) } }
    fun load(t: Tab) {
        val d = t.dir
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { FileOps.list(d, sort, desc, hidden || t.all) } }
            if (t.dir != d) return@launch
            t.files = r.getOrDefault(emptyList()); t.error = r.exceptionOrNull()?.message; t.loading = false; if (r.isSuccess) { t.seen[d.path] = t.files } else { t.seen.remove(d.path) }
            val s = t.files.toSet(); t.selected.removeAll { it !in s }
        }
    }
    fun go(t: Tab, d: File) { if (t.dir == d) return; t.focus = null; t.selected.clear(); t.error = null
        if (!Roots.inside(t.dir, d)) t.spots.keys.removeAll { it == d.path || it.startsWith(d.path + "/") } // 新进去的从头看，返回上层的回到原处
        val old = t.seen[d.path]; t.files = old ?: emptyList(); t.loading = old == null; t.dir = d; load(t) }
    /** 直接打开放这个文件的文件夹 */
    fun reveal(f: File) { val d = f.parentFile ?: return; if (!d.isDirectory) { message = "这个文件夹已经不在了"; return }
        panes[0].tab.seen.remove(d.path); openDir(d); panes[0].tab.focus = f }
    fun openDir(d: File, all: Boolean = false) {
        active = 0; val p = panes[0]; p.tab.all = all; panes[1].tab.all = all
        if (p.tab.dir == d) load(p.tab) else go(p.tab, d)
        if (dual) go(panes[1].tab, d)
        if (stack.last() != Screen.Browser) { stack.remove(Screen.Browser); stack += Screen.Browser }
    }
    fun newTab(p: Pane) { if (p.tabs.size < 8) { p.tabs += Tab(p.tab.dir); p.index = p.tabs.lastIndex; load(p.tab) } }
    fun closeTab(p: Pane, i: Int) { if (p.tabs.size > 1) { p.tabs.removeAt(i); if (p.index > i || p.index > p.tabs.lastIndex) p.index-- } }
    fun push(s: Screen) { stack += s }
    fun back(): Boolean {
        if (stack.last() == Screen.Browser) {
            val t = panes[active].tab
            if (t.selected.isNotEmpty()) { t.selected.clear(); return true }
            if (dual) { val l = panes[0].tab; val r = panes[1].tab
                if (r.dir != l.dir && r.dir.parentFile != l.dir && r.dir !in Roots.list) { go(r, r.dir.parentFile!!); return true }
                if (l.dir !in Roots.list) { val d = l.dir; go(l, d.parentFile!!); go(r, d); active = 0; return true }
                if (r.dir != l.dir) { go(r, l.dir); active = 0; return true }
                if (stack.size > 1) stack.removeAt(stack.lastIndex); return true }
            if (t.dir !in Roots.list) { t.dir.parentFile?.let { go(t, it); return true } }
        }
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }
        return false
    }
    private fun save(f: android.content.SharedPreferences.Editor.() -> Unit) = sp.edit().apply(f).apply()
    /** 双栏：左边选文件夹，右边显示里面的内容 */
    fun toggleDual() { dual = !dual; val l = panes[0].tab; val r = panes[1].tab; val d = l.dir
        if (dual) { if (d in Roots.list) go(r, d) else { go(r, d); go(l, d.parentFile!!) } } else go(l, r.dir)
        active = 0; save { putBoolean("dual", dual) }; refresh() }
    fun pickLeft(f: File) { val l = panes[0].tab; val r = panes[1].tab; if (r.dir == f) { go(l, f) } else { go(r, f); active = 1 } }
    var style by mutableStateOf(sp.getString("style", "auto")!!); private set
    fun pickStyle(s: String) { style = s; save { putString("style", s) } }
    fun toggleGrid() { grid = !grid; save { putBoolean("grid", grid) } }
    fun toggleHidden() { hidden = !hidden; save { putBoolean("hidden", hidden) }; refresh() }
    fun sortBy(s: SortBy) { if (s == sort) desc = !desc else { sort = s; desc = s == SortBy.TIME || s == SortBy.SIZE }; save { putInt("sort", sort.ordinal); putBoolean("desc", desc) }; refresh() }
    fun toggleMark(d: File) { if (!marks.remove(d)) marks += d; save { putString("marks", JSONArray(marks.map { it.path }).toString()) } }

    // ---- 私密文件夹 ----
    /** 打开后才有；锁上就清掉 */
    var vaultKey by mutableStateOf<ByteArray?>(null); private set
    var vaultItems by mutableStateOf<List<Vault.Item>?>(null); private set
    var vaultBad by mutableIntStateOf(0); private set
    /** 选好、等打开后放进去的文件 */
    var vaultIn by mutableStateOf<List<File>>(emptyList())
    val vaultTemp = File(app.cacheDir, "private").also { it.deleteRecursively() }
    private var vaultLeft = 0L; private var vaultLock: kotlinx.coroutines.Job? = null; private var vaultFails = 0; private var vaultUntil = 0L
    fun inVault(f: File) = Roots.inside(f, vaultTemp)
    fun openVault(k: ByteArray) { vaultKey = k; vaultFails = 0; viewModelScope.launch(Dispatchers.IO) { runCatching { Vault.cleanParts() } }; loadVault() }
    /** 返回错误提示；null 表示打开了 */
    suspend fun tryVault(pw: String, new: Boolean): String? { val now = System.currentTimeMillis(); if (now < vaultUntil) return "输错次数太多，请 ${(vaultUntil - now) / 1000 + 1} 秒后再试"
        val r = withContext(Dispatchers.IO) { runCatching { if (new) Vault.create(pw) else Vault.unlock(pw) } }
        r.getOrNull()?.let { openVault(it); return null }
        val e = r.exceptionOrNull()!!; if (e is Vault.WrongPassword && ++vaultFails >= 5) { vaultFails = 0; vaultUntil = now + 60_000 }; if (e !is Vault.WrongPassword) Log.add("私密文件夹", e); return e.message ?: "打不开" }
    fun loadVault() { val k = vaultKey ?: return; viewModelScope.launch { val r = withContext(Dispatchers.IO) { runCatching { Vault.list(k) } }; if (vaultKey === k) { vaultItems = r.getOrNull()?.first ?: emptyList(); vaultBad = r.getOrNull()?.second ?: 0 } } }
    fun lockVault() { if (vaultKey == null && !vaultTemp.exists()) return; vaultKey = null; vaultItems = null; vaultIn = emptyList(); val i = stack.indexOf(Screen.Vault); if (i > 0) while (stack.size > i) stack.removeAt(stack.lastIndex)
        if (vaultTemp.exists()) coil.Coil.imageLoader(getApplication()).memoryCache?.clear(); CoroutineScope(Dispatchers.IO).launch { vaultTemp.deleteRecursively() } }
    /** 离开软件一分钟后自动锁上 */
    private fun leaveVault() { if (vaultKey == null) return; vaultLeft = android.os.SystemClock.elapsedRealtime(); vaultLock?.cancel(); vaultLock = viewModelScope.launch { delay(60_000); lockVault() } }
    fun backVault() { vaultLock?.cancel(); vaultLock = null; if (vaultLeft > 0 && android.os.SystemClock.elapsedRealtime() - vaultLeft > 60_000) lockVault(); vaultLeft = 0 }
    fun toVault(l: List<File>) { vaultIn = l; if (Screen.Vault in stack) while (stack.last() != Screen.Vault) stack.removeAt(stack.lastIndex) else push(Screen.Vault) }
    fun hide(l: List<File>, done: () -> Unit = {}) { val k = vaultKey ?: return; run("正在放进私密文件夹", done = { r: Pair<Int, String?> -> drop(l); loadVault(); message = "已放进 ${r.first} 个文件" + (r.second?.let { "，有的没放进去：$it" } ?: ""); done() }, onError = { loadVault(); false }) { p ->
        var n = 0; var err: String? = null
        l.forEach { top -> val fs = if (top.isDirectory) ArrayList<File>().also { o -> Search.walk(top, p) { f -> o += f } } else listOf(top)
            fs.forEach { f -> try { com.dm.filemanager.ui.ThumbCache.forget(getApplication(), f); Vault.put(f, k, com.dm.filemanager.ui.Thumb.small(f), p); n++ } catch (e: Cancelled) { throw e } catch (e: Exception) { err = e.message } }
            // 只清掉已经搬空的文件夹
            if (top.isDirectory) top.walkBottomUp().filter { it.isDirectory && it.list()?.isEmpty() == true }.forEach { it.delete() } }
        n to err } }
    fun unhide(l: List<Vault.Item>, done: () -> Unit = {}) { val k = vaultKey ?: return; run("正在取出", done = { t: List<File> -> loadVault(); done(); message = if (t.size == 1) "已取出到 " + com.dm.filemanager.ui.pretty(t[0].parentFile!!) else "已取出 ${t.size} 个文件，放回原来的位置" }, onError = { loadVault(); false }) { p -> l.map { Vault.take(it, k, p) } } }
    fun dropVault(l: List<Vault.Item>, done: () -> Unit = {}) = run("正在彻底删除", done = { n: Int -> loadVault(); message = "已彻底删除 $n 个文件"; done() }) { p -> l.count { p.say(it.name); it.file.delete() } }
    /** 临时解开给自带的查看器看，锁上时删除 */
    fun peekVault(l: List<Vault.Item>, at: Int, show: (List<File>, Int) -> Unit) { val k = vaultKey ?: return; run("正在打开", done = { r: List<File> -> if (vaultKey === k) show(r, at.coerceIn(r.indices)) else vaultTemp.deleteRecursively() }) { p ->
        l.map { i -> val f = File(vaultTemp, i.file.nameWithoutExtension + "/" + i.name); if (!f.isFile || f.length() != i.size) { f.parentFile!!.mkdirs(); Vault.export(i, k, f, p) }; f } } }

    // ---- 上传日志（和其他 DM 软件同样的办法：点了才传，传到作者的私有仓库 dm-logs）----
    var logKey: () -> com.dm.core.LogUpload.Builtin? = { com.dm.core.LogUpload.builtin(runCatching { getApplication<Application>().assets.open("logkey.dat").use { it.readBytes().decodeToString() } }.getOrNull()) }
    /** 第一次要先说清楚传什么、给谁 */
    var logAgreed by mutableStateOf(sp.getBoolean("logAgreed", false)); private set
    var logDone by mutableStateOf<Pair<Boolean, String>?>(null)
    fun logText() = "DM文件管理器 v${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n" + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", java.util.Locale.US).format(java.util.Date()) + "\n存储：" + roots.joinToString { it.first + " 剩 " + size(it.second.usableSpace) } + "\n自动备份：${Backup.auto(getApplication())} ${Backup.target(getApplication())?.kind ?: "没选"}，后台运行：${AutoBackup.free(getApplication())}，自动整理：$tidyAuto\n\n" + Log.text().ifEmpty { "没有出错记录" }
    fun uploadLog() { logAgreed = true; save { putBoolean("logAgreed", true) }; val k = logKey(); if (k == null) { logDone = false to "这个版本没有带日志仓库，请更新到最新版，或者点“导出”发给作者"; return }
        run("正在把日志交给开发者", onError = { e -> Log.add("上传日志", e); logDone = false to (e.message ?: "网络不通，请稍后再试"); true }, done = { n: String -> logDone = true to "日志已经交给开发者：$n" }) {
            val path = com.dm.core.LogUpload.pathFor("android-files", Build.MODEL, java.util.Date()); com.dm.core.LogUpload.upload(k.repo, k.token, k.branch, path, logText().toByteArray()); path.substringAfterLast('/') } }

    // ---- 图片工具 ----
    fun makePdf(l: List<File>, done: () -> Unit) = run("正在合成 PDF", done = { f: File -> done(); push(Screen.Pdf(f)); message = "已保存到 " + com.dm.filemanager.ui.pretty(f.parentFile!!) }) { p ->
        val d = File(roots[0].second, "Documents"); if (!d.isDirectory && !d.mkdirs()) throw java.io.IOException("无法创建文件夹")
        Kit.pdf(l, FileOps.unique(d, "图片_" + java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(java.util.Date()) + ".pdf"), p).also { scanned(listOf(it)) } }
    fun shrink(l: List<File>, level: Kit.Level, swap: Boolean, done: () -> Unit) = run("正在压缩", done = { r: List<Long> -> done(); message = if (r[0] == 0L) "已经很小了，不用再压缩" else "压缩了 ${r[0]} 个，从 ${size(r[1])} 变成 ${size(r[2])}" + (if (r[3] > 0) "；${r[3]} 个已经很小，没有动" else "") + (if (r[4] > 0) "；${r[4]} 个压缩不了" else "") }) { p ->
        var n = 0L; var a = 0L; var b = 0L; var skip = 0L; var bad = 0L; val made = ArrayList<File>()
        l.forEachIndexed { i, f -> p.say("${i + 1} / ${l.size}  ${f.name}"); val old = f.length()
            try { val t = if (Kind.of(f.name) == Kind.VIDEO) VideoShrink.run(getApplication(), f, level, p) else Kit.shrink(f, level)
                if (t == null) skip++ else { n++; a += old; b += t.length(); made += t; if (swap) Trash.put(f) } } catch (e: Cancelled) { scanned(made); throw e } catch (e: Exception) { bad++; Log.add("压缩", e) } }
        scanned(made); listOf(n, a, b, skip, bad) }
    private fun scanned(l: List<File>) { if (testRoots == null) android.media.MediaScannerConnection.scanFile(getApplication(), l.map { it.path }.toTypedArray(), null, null) }

    // ---- 锁住的应用文件夹 ----
    val lockedTemp = File(app.cacheDir, "locked")
    /** 只是临时拷来看的文件：改了也写不回去 */
    fun onlyView(f: File) = inVault(f) || Roots.inside(f, lockedTemp)
    fun viewLocked(i: Locked.Item, show: (File) -> Unit) = run("正在打开", done = show) { p -> lockedTemp.deleteRecursively(); lockedTemp.mkdirs(); File(lockedTemp, i.name).also { Locked.copy(i, it, p) } }
    fun copyLocked(l: List<Locked.Item>, from: String, done: () -> Unit) = run("正在拷出来", done = { d: File -> done(); message = "已拷到 " + com.dm.filemanager.ui.pretty(d) }) { p -> val d = File(roots[0].second, "Download/应用文件/" + from.replace('/', '_')); if (!d.isDirectory && !d.mkdirs()) throw java.io.IOException("无法创建文件夹")
        l.forEach { i -> val t = FileOps.unique(d, i.name); try { Locked.copy(i, t, p) } catch (e: Exception) { if (t.exists()) FileOps.purge(t); throw e } }; d }
    fun deleteLocked(l: List<Locked.Item>, done: () -> Unit) = run("正在彻底删除", done = { n: Int -> message = "已删除 $n 项"; done() }) { p -> var n = 0; l.forEach { p.say(it.name); Locked.delete(it); n++ }; n }

    // ---- 备份 ----
    fun backupNow() { val c = getApplication<Application>(); Backup.unhold(c); com.dm.filemanager.web.BackupService.start(c) }
    /** 打开软件时也看一次；真正备份在前台服务里，切走、黑屏都不停 */
    private var backupAt = 0L
    fun backupAuto() { val c = getApplication<Application>(); val now = System.currentTimeMillis(); if (testRoots != null || !granted || !Backup.auto(c)) return
        if (backupAt == 0L) AutoBackup.plan(c); if (now - backupAt < 10 * 60_000L) return; backupAt = now
        viewModelScope.launch(Dispatchers.IO) { runCatching { AutoBackup.go(c) }.onFailure { Log.add("自动备份", it) } } }
    fun switchBackup(on: Boolean) { val c = getApplication<Application>(); Backup.auto(c, on); Backup.unhold(c); AutoBackup.plan(c); backupAt = 1; if (on) backupAuto() }
    fun saveSettings() = run("正在备份设置", done = { f: File -> message = "已保存到 " + com.dm.filemanager.ui.pretty(f.parentFile!!) + "/" + f.name }) { val d = File(roots[0].second, "Download/DM备份"); if (!d.isDirectory && !d.mkdirs()) throw java.io.IOException("无法创建文件夹")
        FileOps.unique(d, "文件管理器设置_" + java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date()) + ".json").apply { writeText(Settings.out(getApplication())) } }
    fun loadSettings(c: Context, u: android.net.Uri, done: () -> Unit) = run("正在恢复设置", done = { _: Int -> reload(); message = "设置已恢复"; done() }) { val t = c.contentResolver.openInputStream(u)!!.use { i -> val b = java.io.ByteArrayOutputStream(); val x = ByteArray(8192); while (true) { val n = i.read(x); if (n < 0) break; b.write(x, 0, n); if (b.size() > 1 shl 20) throw java.io.IOException("这不是设置文件") }; b.toString("UTF-8") }; Settings.load(getApplication(), t) }
    private fun reload() { grid = sp.getBoolean("grid", false); hidden = sp.getBoolean("hidden", false); sort = SortBy.entries[sp.getInt("sort", 0)]; desc = sp.getBoolean("desc", false); style = sp.getString("style", "auto")!!; autoUp = sp.getBoolean("autoUp", true)
        val t = sp.getBoolean("tidyAuto", false); tidyAuto = t; TidyJob.plan(getApplication(), t); if (sp.getBoolean("dual", false) != dual) toggleDual(); marks.clear(); readMarks(); refresh() }
    /** 从桌面快捷按钮进来 */
    fun jump(to: String) { if (!granted || job != null) return; while (stack.size > 1) stack.removeAt(stack.lastIndex); val main = roots[0].second
        when (to) { "images" -> push(Screen.Find(Kind.IMAGE, null)); "down" -> File(main, "Download").let { if (it.isDirectory) openDir(it) }; "quick" -> push(Screen.Quick); "pc" -> push(Screen.Pc); "private" -> push(Screen.Vault); "clean" -> push(Screen.Photos); "search" -> push(Screen.Find(null, null)) } }

    // ---- 自动整理下载 ----
    val tidyLog = File(app.filesDir, "tidy.json"); val downloads get() = File(roots.firstOrNull()?.second ?: Environment.getExternalStorageDirectory(), "Download")
    var tidyAuto by mutableStateOf(sp.getBoolean("tidyAuto", false)); private set
    private var tidyAt = 0L
    fun switchTidy(on: Boolean) { tidyAuto = on; save { putBoolean("tidyAuto", on) }; TidyJob.plan(getApplication(), on); tidyAt = 0; if (on) tidyNow() }
    /** 自动整理只动放了一天以上的，正在用的不会突然搬走 */
    fun tidyNow() { val now = System.currentTimeMillis(); if (!tidyAuto || !granted || now - tidyAt < 10 * 60_000L) return; tidyAt = now
        viewModelScope.launch { val n = withContext(Dispatchers.IO) { runCatching { Tidy.run(downloads, tidyLog, 86400_000L, true) }.onFailure { Log.add("自动整理", it) }.getOrDefault(0) }; if (n > 0) { message = "已自动整理下载里的 $n 个文件"; refresh() } } }

    /** 所有耗时操作都走这里：显示进度、可取消、结束后刷新 */
    fun <T> run(title: String, onError: (Throwable) -> Boolean = { false }, done: (T) -> Unit = {}, block: (Progress) -> T) {
        if (job != null) { message = "请等当前操作完成"; return }
        val j = Job2(title); job = j
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { block(Progress({ j.cancelled }) { j.text = it }) } }
            job = null; refresh()
            r.onSuccess(done).onFailure { if (!onError(it)) { if (it !is Cancelled) Log.add(title, it); message = it.message ?: "操作失败" } }
        }
    }
    /** 删完马上从看得见的列表里去掉，不等重新读取 */
    private fun drop(l: List<File>) { val gone = l.filterNot { it.exists() }.toSet(); if (gone.isEmpty()) return
        panes.forEach { p -> p.tabs.forEach { t -> t.files = t.files.filter { it !in gone }; t.selected.removeAll { it in gone }; t.seen.replaceAll { _, v -> v.filter { it !in gone } } } }
        recent = recent.filter { it !in gone } }
    fun trash(l: List<File>, done: () -> Unit = {}) = run("正在删除", done = { n: Int -> drop(l); message = "已把 $n 项放进回收站"; done() }) { p ->
        l.forEach { p.say(it.name); Trash.put(it) }; l.size }
    fun paste(c: Clip, dest: File, how: Conflict) = run(if (c.move) "正在移动" else "正在复制", done = { n: Int ->
        if (c.move) clip = null; message = if (n == 0) "没有需要处理的文件" else "已${if (c.move) "移动" else "复制"} $n 项" }) { FileOps.transfer(c.files, dest, c.move, how, it) }

    companion object { var testRoots: List<Pair<String, File>>? = null }
}
