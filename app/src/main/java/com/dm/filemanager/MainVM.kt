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
    data class Find(val kind: Kind?, val dir: File?) : Screen
    data object Duplicates : Screen
    data object Space : Screen
    data object Junk : Screen
    data object Apps : Screen
    data object Trash : Screen
    data object Pc : Screen
    data object About : Screen
    data object MyApps : Screen
    data class Help(val page: String) : Screen
    data class Zip(val file: File) : Screen
    data class Images(val files: List<File>, val index: Int) : Screen
    data class Media(val file: File) : Screen
    data class Text(val file: File) : Screen
    data class Pdf(val file: File) : Screen
}

class Tab(start: File) {
    var dir by mutableStateOf(start)
    var files by mutableStateOf<List<File>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(true)
    val selected = mutableStateListOf<File>()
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
    var clip by mutableStateOf<Clip?>(null)
    var job by mutableStateOf<Job2?>(null); private set
    var message by mutableStateOf<String?>(null)
    /** 文件有变化时加一，各页面据此重新读取 */
    var version by mutableIntStateOf(0)
    var update by mutableStateOf<Update.Info?>(null)
    var updateText by mutableStateOf("打开软件时会自动检查"); private set
    fun checkUpdate() { updateText = "正在检查…"
        viewModelScope.launch { val r = withContext(Dispatchers.IO) { runCatching { Update.check(BuildConfig.VERSION_NAME) } }
            r.onSuccess { update = it.takeIf { x -> x.newer }; updateText = if (it.newer) "有新版本 ${it.latest}" else "已经是最新版" }.onFailure { updateText = "没有查到，请检查网络后再试" } } }

    init { JSONArray(sp.getString("marks", "[]")).let { a -> repeat(a.length()) { i -> marks += File(a.getString(i)) } } }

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
        panes.forEach { p ->
            p.tabs.removeAll { t -> Roots.of(t.dir) == null } // 拔掉的卡
            if (p.tabs.isEmpty()) { p.tabs += Tab(roots[0].second); p.index = 0 }
        }
        refresh()
    }
    fun refresh() { version++; panes.forEachIndexed { i, p -> if (i == 0 || dual) p.tabs.forEach(::load) } }
    fun load(t: Tab) {
        val d = t.dir
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { FileOps.list(d, sort, desc, hidden) } }
            if (t.dir != d) return@launch
            t.files = r.getOrDefault(emptyList()); t.error = r.exceptionOrNull()?.message; t.loading = false
            val s = t.files.toSet(); t.selected.removeAll { it !in s }
        }
    }
    fun go(t: Tab, d: File) { t.selected.clear(); t.files = emptyList(); t.loading = true; t.dir = d; load(t) }
    fun openDir(d: File) {
        active = 0; val p = panes[0]
        go(p.tab, d); if (stack.last() != Screen.Browser) { stack.remove(Screen.Browser); stack += Screen.Browser }
    }
    fun newTab(p: Pane) { if (p.tabs.size < 8) { p.tabs += Tab(p.tab.dir); p.index = p.tabs.lastIndex; load(p.tab) } }
    fun closeTab(p: Pane, i: Int) { if (p.tabs.size > 1) { p.tabs.removeAt(i); if (p.index > i || p.index > p.tabs.lastIndex) p.index-- } }
    fun push(s: Screen) { stack += s }
    fun back(): Boolean {
        if (stack.last() == Screen.Browser) {
            val t = panes[active].tab
            if (t.selected.isNotEmpty()) { t.selected.clear(); return true }
            if (t.dir !in Roots.list) { t.dir.parentFile?.let { go(t, it); return true } }
        }
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }
        return false
    }
    private fun save(f: android.content.SharedPreferences.Editor.() -> Unit) = sp.edit().apply(f).apply()
    fun toggleDual() { dual = !dual; if (!dual) active = 0; save { putBoolean("dual", dual) }; refresh() }
    fun toggleGrid() { grid = !grid; save { putBoolean("grid", grid) } }
    fun toggleHidden() { hidden = !hidden; save { putBoolean("hidden", hidden) }; refresh() }
    fun sortBy(s: SortBy) { if (s == sort) desc = !desc else { sort = s; desc = s == SortBy.TIME || s == SortBy.SIZE }; save { putInt("sort", sort.ordinal); putBoolean("desc", desc) }; refresh() }
    fun toggleMark(d: File) { if (!marks.remove(d)) marks += d; save { putString("marks", JSONArray(marks.map { it.path }).toString()) } }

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
    fun trash(l: List<File>, done: () -> Unit = {}) = run("正在删除", done = { n: Int -> message = "已把 $n 项放进回收站"; done() }) { p ->
        l.forEach { p.say(it.name); Trash.put(it) }; l.size }
    fun paste(c: Clip, dest: File, how: Conflict) = run(if (c.move) "正在移动" else "正在复制", done = { n: Int ->
        if (c.move) clip = null; message = if (n == 0) "没有需要处理的文件" else "已${if (c.move) "移动" else "复制"} $n 项" }) { FileOps.transfer(c.files, dest, c.move, how, it) }

    companion object { var testRoots: List<Pair<String, File>>? = null }
}
