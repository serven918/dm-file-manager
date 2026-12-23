import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val ver = groovy.json.JsonSlurper().parse(rootProject.file("version.json")) as Map<*, *>
// 签名钥匙不在仓库里；没有它时只能打调试包
val keyFile = rootProject.file("dm-files-release.jks")
val keyPass = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("password") }
// logkey.dat：日志仓库的钥匙（打乱过，和其他 DM 软件一样），不在代码仓库里；没有它时“上传日志”不能用
val notes = tasks.register<Copy>("copyNotes") { from(rootProject.file("CHANGELOG.md"), rootProject.file("logkey.dat")); into(layout.buildDirectory.dir("notes")) }
tasks.named("preBuild") { dependsOn(notes) }
// libarchive 只有 Java 接口和 .so，没有用到新系统的资源；它声明要用更新的 compileSdk 只是打包时的默认值
tasks.matching { it.name.startsWith("check") && it.name.endsWith("AarMetadata") }.configureEach { enabled = false }
android {
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("notes"))
    namespace = "com.dm.filemanager"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.dm.filemanager"
        minSdk = 26
        targetSdk = 34
        versionCode = ver["code"] as Int
        versionName = ver["version"] as String
        ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a") } // 手机都是 ARM，去掉电脑模拟器用的可以小 5 MB
    }
    signingConfigs { if (keyFile.exists() && keyPass != null) create("dm") { storeFile = keyFile; storePassword = keyPass; keyAlias = "dm"; keyPassword = keyPass } }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.findByName("dm") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi")
    }
    buildFeatures { compose = true; buildConfig = true; aidl = true }
    packaging { resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/**") }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "2g"; it.systemProperty("robolectric.graphicsMode", "NATIVE"); System.getenv("DM_NATIVE")?.let { d -> it.systemProperty("java.library.path", d) } } } }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("net.lingala.zip4j:zip4j:2.11.5")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
    implementation("me.zhanghai.android.libarchive:library:1.1.7")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
