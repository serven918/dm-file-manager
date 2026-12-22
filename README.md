# DM文件管理器

安卓文件管理器（Android 8.0 及以上），免费无广告。

## 功能

- **浏览**：列表/网格、排序、路径导航、分类、收藏、标签页、双栏
- **文件**：复制、移动、重命名、批量改名、新建、分享、回收站
- **查找**：按文件名、类型、文字内容搜索，查找重复文件
- **查看**：图片、视频、音乐、文本编辑、PDF
- **压缩包**：ZIP 压缩和加密；解压 ZIP、7z、TAR、GZ、BZ2、XZ；不解压也能看（暂不支持 RAR）
- **清理**：空间分析、垃圾清理、SD 卡/U 盘、应用卸载、安装包备份
- **电脑连接**：同一个 Wi-Fi 下，用电脑浏览器查看、上传、下载、删除手机文件
- **关于 / 我的软件**：检查更新、使用说明、协议、其他 DM 软件下载

## 下载安装

安装包在 [release](release) 文件夹，点文件名进去，再点右上角的下载按钮。

## 自己构建

需要 JDK 17 以上、Android SDK 35 和 Gradle 8.9 以上：

```
gradle :app:testDebugUnitTest
gradle :app:assembleRelease
```

签名钥匙 `dm-files-release.jks` 和密码文件 `keystore.properties` **没有上传**。打正式包前请把自己保存的这两个文件放回项目根目录；换了钥匙，已安装的用户就无法直接更新。

发新版本：改 `version.json`（`version` 和 `code` 都要变大）和 `CHANGELOG.md`，构建后把安装包放进 `release/`，文件名为 `DM-files-版本号.apk`。
