package com.dm.filemanager

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.dm.filemanager.ui.DMApp

class MainActivity : ComponentActivity() {
    private val vm: MainVM by viewModels()
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge(navigationBarStyle = androidx.activity.SystemBarStyle.auto(0, 0))
        // 不让系统在导航键后面垫一层白底：看图时白色按键会看不见
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        vm.checkAccess()
        setContent { DMApp(vm, ::askAccess) }; if (b == null) go(intent)
    }
    private fun go(i: Intent?) { i?.getStringExtra("go")?.let { i.removeExtra("go"); vm.jump(it) } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); go(i) }
    // 从设置页授权回来，或插拔 SD 卡、U 盘后回来，都重新读取一次
    override fun onResume() { super.onResume(); vm.backVault(); vm.checkAccess(); vm.tidyNow(); vm.backupAuto(); Widget.refresh(this); vm.autoCheck(); com.dm.filemanager.web.Quick.show(true) }
    override fun onStart() { super.onStart(); com.dm.filemanager.web.Quick.show(true) }
    override fun onStop() { com.dm.filemanager.web.Quick.show(false); vm.left(); super.onStop() }
    private fun askAccess() {
        if (Build.VERSION.SDK_INT >= 30) try {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        } catch (e: Exception) { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        else requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
    }
}
