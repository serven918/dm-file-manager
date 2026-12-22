package com.dm.core;

/** 快传代码用的日志，只写到系统日志 */
final class DmLog {
    private DmLog() { }
    static void w(String s) { android.util.Log.i("DM", s); }
}
