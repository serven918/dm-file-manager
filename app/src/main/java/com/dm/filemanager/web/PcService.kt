package com.dm.filemanager.web

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dm.filemanager.MainActivity
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom

object Pc {
    var url by mutableStateOf<String?>(null)
    var pin by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    /** 电脑端每改动一次就加一，手机界面据此刷新 */
    var changes by mutableIntStateOf(0)
    fun start(c: Context) { error = null; c.startForegroundService(Intent(c, PcService::class.java)) }
    fun stop(c: Context) { c.stopService(Intent(c, PcService::class.java)) }
    /** 只用 Wi-Fi、热点或有线网，不用移动数据 */
    fun lanIp(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.sortedBy { n ->
            listOf("wlan", "swlan", "ap", "softap", "eth", "rndis", "usb").indexOfFirst { n.name.startsWith(it) }.let { if (it < 0) 99 else it }
        }.filter { n -> listOf("wlan", "swlan", "ap", "softap", "eth", "rndis", "usb", "br").any { n.name.startsWith(it) } }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()
}

class PcService : Service() {
    private var server: WebServer? = null
    private var wifi: WifiManager.WifiLock? = null
    private var cpu: PowerManager.WakeLock? = null
    override fun onBind(i: Intent?) = null
    @Suppress("DEPRECATION")
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("pc", "电脑连接", NotificationManager.IMPORTANCE_LOW))
        show("正在启动…")
        if (server != null) { show(Pc.url ?: ""); return START_NOT_STICKY }
        val ip = Pc.lanIp()
        if (ip == null) { Pc.error = "请先让手机连上 Wi-Fi，或打开手机热点"; stopSelf(); return START_NOT_STICKY }
        val pin = (SecureRandom().nextInt(900000) + 100000).toString()
        val html = assets.open("pc.html").bufferedReader().readText()
        for (port in 8080..8090) {
            val s = WebServer(ip, port, pin, html) { android.os.Handler(mainLooper).post { Pc.changes++ } }
            if (runCatching { s.start(60_000, true) }.isSuccess) { server = s; Pc.pin = pin; Pc.url = "http://$ip:$port"; break }
        }
        if (server == null) { Pc.error = "启动失败，请重试"; stopSelf(); return START_NOT_STICKY }
        wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "dm:pc").apply { acquire() }
        cpu = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dm:pc").apply { acquire(12 * 3600_000L) }
        show("${Pc.url}  密码 $pin")
        return START_NOT_STICKY
    }
    private fun show(text: String) {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, PcService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "pc").setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("电脑可以管理手机文件").setContentText(text)
            .setContentIntent(open).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE).addAction(Notification.Action.Builder(null, "断开", stop).build()).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(1, n)
    }
    override fun onDestroy() {
        server?.stop(); server = null; Pc.url = null; Pc.pin = ""
        runCatching { wifi?.release() }; runCatching { cpu?.release() }
        super.onDestroy()
    }
}
