@file:Suppress("UnstableApiUsage")

import com.android.build.api.variant.FilterConfiguration
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.aboutlibraries)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

aboutLibraries {
    export {
        outputFile = file("src/main/assets/aboutlibraries.json")
        prettyPrint = true
    }
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

val copyChangelog = tasks.register<Copy>("copyChangelog") {
    description = "复制 /CHANGELOG.md 到 assets"
    from(rootProject.file("CHANGELOG.md"))
    into(layout.projectDirectory.dir("src/main/assets"))
}

tasks.matching {
    (it.name.startsWith("merge") && it.name.endsWith("Assets")) || it.name.contains("lint", ignoreCase = true)
}.configureEach {
    dependsOn(copyChangelog)
}

android {
    namespace = "top.jursin.hyperschedule"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "top.jursin.hyperschedule"
        minSdk = 26
        targetSdk = 37
        versionCode = 8
        versionName = "0.8.0"

    }

    val releaseStoreFile = localProps.getProperty("signing.storeFile", "")
    if (releaseStoreFile.isNotEmpty()) {
        signingConfigs {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = localProps.getProperty("signing.storePassword", "")
                keyAlias = localProps.getProperty("signing.keyAlias", "")
                keyPassword = localProps.getProperty("signing.keyPassword", "")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (releaseStoreFile.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        aidl = true
    }

    testOptions {
        unitTests {
            // Robolectric 要读通知渠道、字符串等资源
            isIncludeAndroidResources = true
            // android-all 由 Robolectric 运行时自行下载，直连 Maven Central 常被中断，走镜像
            all {
                it.systemProperty("robolectric.dependency.repo.id", "aliyun-public")
                it.systemProperty("robolectric.dependency.repo.url", "https://maven.aliyun.com/repository/public")
                // Robolectric 要加载 native runtime，JDK 24 起不加这个会打印受限方法警告
                it.jvmArgs("--enable-native-access=ALL-UNNAMED")
            }
        }
    }

    androidResources {
        localeFilters += listOf("zh", "b+zh+Hant", "zh-rTW", "zh-rHK", "en")
    }

    packaging {
        resources {
            excludes +=
                listOf(
                    "META-INF/*.version",
                    "META-INF/androidx/**/LICENSE.txt",
                    "META-INF/org/**/LICENSE.txt",
                    "META-INF/com/android/build/**",
                    "META-INF/com/mikepenz/**",
                    "META-INF/version-control-info.textproto",
                    "DebugProbesKt.bin",
                    "kotlin/**",
                )
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
}

// 产物按架构命名
androidComponents {
    onVariants { variant ->
        val buildType = variant.buildType ?: variant.name
        variant.outputs.forEach { output ->
            val abi =
                output.filters
                    .firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }
                    ?.identifier
            output.outputFileName.set("hyperschedule-${abi ?: "universal"}-$buildType.apk")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.miuix.nav)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.aboutlibraries.core)
    implementation(libs.aboutlibraries.compose.core)
    implementation(libs.shevery.api)
    implementation(libs.shevery.provider)
    implementation(files("libs/xms-wearable-lib_1.4_release.aar"))
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
