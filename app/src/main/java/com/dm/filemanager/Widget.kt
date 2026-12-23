package com.dm.filemanager

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.widget.RemoteViews
import com.dm.filemanager.core.size

/** 桌面快捷按钮 */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { ids.forEach { m.updateAppWidget(it, views(c)) } }
    companion object {
        fun views(c: Context) = RemoteViews(c.packageName, R.layout.widget).apply {
            fun open(id: Int, n: Int, go: String?) = setOnClickPendingIntent(id, PendingIntent.getActivity(c, 900 + n, Intent(c, MainActivity::class.java).setAction("dm.widget.$n").putExtra("go", go).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            open(R.id.w_root, 0, null); open(R.id.w1, 1, "images"); open(R.id.w2, 2, "down"); open(R.id.w3, 3, "quick"); open(R.id.w4, 4, "clean")
            val d = Environment.getDataDirectory(); setTextViewText(R.id.w_free, "还剩 ${size(d.usableSpace)}，共 ${size(d.totalSpace)}") }
        fun refresh(c: Context) { runCatching { val m = AppWidgetManager.getInstance(c) ?: return; val n = ComponentName(c, Widget::class.java); if (m.getAppWidgetIds(n).isNotEmpty()) m.updateAppWidget(n, views(c)) } }
        /** 让系统弹出“添加到桌面”；桌面不支持时返回 false */
        fun pin(c: Context) = runCatching { val m = AppWidgetManager.getInstance(c); m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(c, Widget::class.java), null, null) }.getOrDefault(false)
    }
}
