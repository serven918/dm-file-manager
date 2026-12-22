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
val notes = tasks.register<Copy>("copyNotes") { from(rootProject.file("CHANGELOG.md")); into(layout.buildDirectory.dir("notes")) }
tasks.named("preBuild") { dependsOn(notes) }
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
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/**") }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "2g"; it.systemProperty("robolectric.graphicsMode", "NATIVE") } } }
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
    implementation("net.lingala.zip4j:zip4j:2.11.5")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
