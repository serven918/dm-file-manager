package com.dm.filemanager;

interface ILocked {
    void destroy() = 16777114;
    /** 每项是“d或f|大小|修改时间|名字”；一次最多 500 项，from 是从第几项开始 */
    String[] list(String path, int from) = 1;
    ParcelFileDescriptor open(String path) = 2;
    boolean delete(String path) = 3;
}
