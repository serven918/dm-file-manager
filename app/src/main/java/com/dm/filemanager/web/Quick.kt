package com.dm.filemanager.web

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.*
import androidx.compose.runtime.*
import com.dm.core.QuickTransfer
import com.dm.filemanager.MainActivity
import com.dm.filemanager.core.size
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/** 快传：和其他 DM 软件（手机、电脑）用同一套规则，同一个 Wi-Fi 里直接传，不经过服务器 */
object Quick {
    class Prog(val send: Boolean, val text: String, val done: Long, val total: Long)
    class Ask(val host: String, val port: Int, val name: String) { @Volatile var closed = false; var then: (() -> Unit)? = null }

    var devices by mutableStateOf<List<QuickTransfer.Device>>(emptyList()); internal set
    /** 每台设备的编号，用来认出配对过的 */
    var ids by mutableStateOf<Map<String, String>>(emptyMap()); internal set
    /** 正在请求连接的设备 */
    var linking by mutableStateOf<String?>(null); internal set
    fun key(d: QuickTransfer.Device) = "${d.host}:${d.port}"
    fun known(d: QuickTransfer.Device) = ids[key(d)]?.let { id -> pairList.any { it.first == id } } == true
    var prog by mutableStateOf<Prog?>(null); private set
    var paused by mutableStateOf(false); private set
    var received by mutableStateOf<List<File>>(emptyList()); private set
    var arrived by mutableStateOf<Pair<String, List<File>>?>(null)
    /** 别人要连这台手机：配对码、对方名字 */
    var incoming by mutableStateOf<Pair<String, String>?>(null)
    private var askState by mutableStateOf<Ask?>(null)
    /** 这台手机在等对方确认；设为空就是取消 */
    var ask: Ask? get() = askState; set(v) { if (v == null) askState?.closed = true; askState = v }
    var askError by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var pairList by mutableStateOf<List<Pair<String, String>>>(emptyList()); internal set
    var changes by mutableIntStateOf(0); private set
    var address by mutableStateOf<String?>(null); private set
    val myName get() = (Build.MODEL?.ifEmpty { null } ?: "手机") + " · DM文件管理器"

    @Volatile private var front = false
    @Volatile private var qt: QuickTransfer? = null
    private var ctl: QuickTransfer.Control? = null
    private var lock: WifiManager.MulticastLock? = null
    private lateinit var app: Context
    private val ui = Handler(Looper.getMainLooper())
    private val batch = ArrayList<File>()
    private val misses = HashMap<String, Int>()

    private val pairs = object : QuickTransfer.Pairs {
        val sp get() = app.getSharedPreferences("qtpairs", Context.MODE_PRIVATE)
        fun all() = runCatching { JSONObject(sp.getString("pairs", "{}")!!) }.getOrDefault(JSONObject())
        @Synchronized override fun id(): String { val v = sp.getString("id", "")!!; if (v.isNotEmpty()) return v
            val n = ByteArray(8).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }; sp.edit().putString("id", n).commit(); return n }
        @Synchronized override fun key(peerId: String): String? = all().optJSONObject(peerId)?.optString("key")?.ifEmpty { null }
        @Synchronized override fun add(peerId: String, name: String?, key: String) { sp.edit().putString("pairs", all().put(peerId, JSONObject().put("key", key).put("name", name?.ifEmpty { null } ?: "对方").put("at", System.currentTimeMillis())).toString()).commit(); load() }
        @Synchronized override fun remove(peerId: String) { sp.edit().putString("pairs", all().apply { remove(peerId) }.toString()).commit(); load() }
        fun load() { val a = all(); val l = a.keys().asSequence().map { it to a.getJSONObject(it).optString("name") }.toList(); ui.post { pairList = l } }
    }
    fun unpair(id: String) = pairs.remove(id)
    private fun bg(f: () -> Unit) { thread(isDaemon = true, name = "快传") { runCatching(f).onFailure { com.dm.filemanager.core.Log.add("快传", it) } } }

    /** 没开界面时（后台自动备份）也能用配对记录 */
    @Synchronized fun ready(c: Context) { if (!::app.isInitialized) { app = c.applicationContext; pairs.load() } }
    /** 软件开着就能收；只收配对过的设备发来的 */
    @Synchronized fun start(c: Context, dir: File) {
        if (!::app.isInitialized) { app = c.applicationContext; pairs.load() }
        if (qt != null) return
        val q = QuickTransfer(myName, "phone", dir, object : QuickTransfer.Listener {
            override fun ask(from: String, files: List<QuickTransfer.FileInfo>, ip: String): Boolean { dir.mkdirs(); val n = files.sumOf { it.size }
                if (n > dir.usableSpace) { ui.post { message = "手机空间不够，没有接收“$from”发来的 ${size(n)}" }; return false }
                return true }
            override fun progress(from: String, name: String, got: Long, size: Long) = set(Prog(false, "正在接收：$name\n来自 $from", got, size))
            override fun file(f: File, from: String) { val t = com.dm.filemanager.core.FileOps.sortInto(f, dir); synchronized(batch) { batch += t }; android.media.MediaScannerConnection.scanFile(app, arrayOf(t.path), null, null) }
            override fun done(from: String, count: Int) { val l = synchronized(batch) { batch.toList().also { batch.clear() } }; set(null)
                ui.post { changes++; if (l.isNotEmpty()) { received = (l + received).take(50); arrived = from to l; if (!front) tell("收到 ${l.size} 个文件", "来自 $from") } } }
        })
        q.setPairs(pairs, object : QuickTransfer.PairListener {
            override fun pairCode(code: String?, from: String) { ui.post { incoming = code?.let { it to from }; if (code != null && !front) tell("$from 想连接快传", "点开后选接受或拒绝") } }
            override fun paired(from: String) { ui.post { message = "已和“$from”连好" } }
        })
        qt = q; bg { try { q.start() } catch (e: Exception) { qt = null; throw e } }
    }
    /** 软件在前面时才需要收别人“找设备”的广播 */
    fun show(on: Boolean) { front = on; if (!::app.isInitialized) return
        if (lock == null) lock = runCatching { (app.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("dm:quick").apply { setReferenceCounted(false) } }.getOrNull()
        runCatching { if (on) lock?.acquire() else lock?.release() } }
    fun accept() { incoming = null; qt?.acceptPair() }
    fun reject() { incoming = null; qt?.rejectPair() }

    /** 在后台线程调用：找一次附近的设备；偶尔漏掉一次的先留着，免得列表跳来跳去 */
    fun scan() { val me = qt; val mine = QuickTransfer.lanIPs(); val l = QuickTransfer.find(1500, QuickTransfer.UDP_PORT).filter { !(it.port == me?.port && it.host in mine) }
        val a = Pc.lanIp()?.let { ip -> me?.port?.takeIf { it > 0 }?.let { "$ip:$it" } }
        val k = ::key
        val old = ids; val found = l.filter { k(it) !in old }.mapNotNull { d -> runCatching { k(d) to QuickTransfer.hello(d.host, d.port)[0] }.getOrNull()?.takeIf { it.second.isNotEmpty() } }
        ui.post { address = a; if (found.isNotEmpty()) ids = ids + found; val now = l.map(k).toSet(); now.forEach { misses.remove(it) }
            val keep = devices.filter { k(it) !in now && misses.merge(k(it), 1, Int::plus)!! < 3 }; devices = (l + keep).sortedBy { it.name } } }

    fun connect(host: String, port: Int, name: String, then: (() -> Unit)? = null) { if (linking != null) return; linking = "$host:$port"; bg {
        val r = runCatching { QuickTransfer.pairRequest(host, port, pairs, myName) }; val p = r.getOrNull(); ui.post { linking = null }
        if (p == null || !p.ok) { ui.post { message = if (p?.blocked == true) "“$name”刚拒绝过，请 ${maxOf(1, (p.wait + 59) / 60)} 分钟后再试" else "连接失败，请确认对方打开了 DM，并在同一个 Wi-Fi" }; return@bg }
        val x = Ask(host, port, name).apply { this.then = then }; ui.post { askError = null; ask = x }
        for (i in 1..180) { Thread.sleep(1000); if (x.closed) return@bg
            val a = runCatching { QuickTransfer.pairConfirm(host, port, pairs, myName, "", true) }.getOrNull() ?: continue
            if (!a.waiting) { finish(x, a); return@bg } }
        ui.post { if (askState === x) { ask = null; message = "对方没有回应，请重新连接" } }
    } }
    fun confirm(x: Ask, code: String) { askError = null; bg { val r = runCatching { QuickTransfer.pairConfirm(x.host, x.port, pairs, myName, code) }.getOrNull()
        if (r == null) ui.post { askError = "没连上，再试一次" } else if (r.wrong) ui.post { askError = "配对码不对" } else finish(x, r) } }
    private fun finish(x: Ask, r: QuickTransfer.PairResult) { ui.post { if (x.closed) return@post; ask = null; x.closed = true
        message = if (r.ok) "已和“${x.name}”连好" else if (r.rejected) "“${x.name}”拒绝了连接" else "配对码过期了，请重新连接"
        if (r.ok) x.then?.invoke() } }

    /** 系统文件选择器选中的文件 */
    fun source(c: Context, u: android.net.Uri): QuickTransfer.Source? = runCatching { val cr = c.applicationContext.contentResolver
        cr.query(u, null, null, null, null)!!.use { q -> q.moveToFirst(); val n = q.getString(q.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)); val s = q.getColumnIndex(android.provider.OpenableColumns.SIZE).let { if (it < 0 || q.isNull(it)) -1L else q.getLong(it) }
            require(s >= 0); object : QuickTransfer.Source { override fun name() = n; override fun size() = s; override fun open() = cr.openInputStream(u)!! } } }.getOrNull()

    /** 备份用：找到指定编号的设备。在后台线程调用 */
    fun locate(id: String): Pair<String, Int>? { devices.firstOrNull { ids[key(it)] == id }?.let { d -> if (runCatching { QuickTransfer.hello(d.host, d.port)[0] == id }.getOrDefault(false)) return d.host to d.port }
        val hold = runCatching { (app.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("dm:backup").apply { acquire() } }.getOrNull()
        try { repeat(3) { QuickTransfer.find(1500, QuickTransfer.UDP_PORT).forEach { d -> if (runCatching { QuickTransfer.hello(d.host, d.port)[0] == id }.getOrDefault(false)) return d.host to d.port } }; return null } finally { runCatching { hold?.release() } } }
    /** 备份用：发一批，发完一个就告诉外面一次 */
    fun push(host: String, port: Int, l: List<File>, stop: () -> Boolean, sent: (Int) -> Unit, on: (Int, String) -> Unit): QuickTransfer.Result { val k = QuickTransfer.Control(); var ok = 0
        val src = l.map { QuickTransfer.fileSource(it) }
        var at = -1; val r = try { QuickTransfer.send(host, port, myName, pairs, src, { i, _, n, _, _ -> if (stop()) k.stopped = true; while (ok < i) sent(ok++); if (i != at) { at = i; on(i, n) } }, k) } catch (e: Exception) { throw java.io.IOException("和对方的连接断了，下次会接着备份", e) }
        while (ok < r.sent) sent(ok++); return r }

    fun send(host: String, port: Int, name: String, l: List<QuickTransfer.Source>, done: () -> Unit = {}) {
        if (l.isEmpty()) return
        if (ctl != null) { message = "请等这次传完"; return }
        val k = QuickTransfer.Control(); ctl = k; paused = false; prog = Prog(true, "正在连接“$name”…", 0, 0); runCatching { app.startForegroundService(Intent(app, QuickService::class.java)) }
        bg { val r = runCatching { QuickTransfer.send(host, port, myName, pairs, l, { i, n, f, s, t -> set(Prog(true, "正在发给 $name（${i + 1}/$n）\n$f", s, t)) }, k) }
            ui.post { ctl = null; paused = false; prog = null; QuickService.show(app, null); val x = r.getOrNull()
                when { x == null -> { r.exceptionOrNull()?.let { com.dm.filemanager.core.Log.add("快传发送", it) }; message = "发送失败，请确认对方还开着，再试一次" }
                    x.needPair -> connect(host, port, name) { send(host, port, name, l, done) }
                    x.ok -> { message = "已发送 ${x.sent} 个文件给“$name”"; done() }
                    x.stopped -> message = "已停止，发完了 ${x.sent} 个"
                    else -> message = "“$name”没有接收" } } }
    }
    fun pause() { ctl?.let { it.paused = !it.paused; paused = it.paused } }
    fun stopSend() { ctl?.stopped = true }
    private fun set(p: Prog?) { ui.post { if (p?.send == true && ctl == null) return@post; if (p == null && ctl != null) return@post; prog = p; QuickService.show(app, p) } }
    private fun tell(t: String, s: String) { runCatching { val nm = app.getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("quick2", "快传提醒", NotificationManager.IMPORTANCE_HIGH))
        nm.notify(31, Notification.Builder(app, "quick2").setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(t).setContentText(s).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()) } }
}

/** 传输时保持运行，切到别的应用也不会断 */
class QuickService : Service() {
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val n = note(this, Quick.prog); if (Build.VERSION.SDK_INT >= 29) startForeground(30, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(30, n)
        if (Quick.prog == null) stopSelf(); return START_NOT_STICKY }
    companion object {
        private var last = 0L
        private fun note(c: Context, m: Quick.Prog?): Notification { c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("quick", "快传进度", NotificationManager.IMPORTANCE_LOW))
            return Notification.Builder(c, "quick").setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(if (m?.send == false) "正在接收" else "正在快传").setContentText(m?.text?.substringAfter("\n") ?: "").setOnlyAlertOnce(true).setOngoing(m != null)
                .setProgress(100, if (m != null && m.total > 0) (m.done * 100 / m.total).toInt() else 0, false).setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build() }
        fun show(c: Context, m: Quick.Prog?) { val nm = c.getSystemService(NotificationManager::class.java)
            if (m == null) { c.stopService(Intent(c, QuickService::class.java)); nm.cancel(30) } else { val t = System.currentTimeMillis(); if (t - last > 500) { last = t; runCatching { nm.notify(30, note(c, m)) } } } }
    }
}
