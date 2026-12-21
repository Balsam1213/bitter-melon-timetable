import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.detekt)
}

// detekt 静态分析门禁（v1.7.1 接入，CI 与 lint 同级）：默认规则 + 本仓覆盖（config/detekt/detekt.yml）；
// Error 级即构建失败（failOnSeverity 显式写出便于排查）
detekt {
    buildUponDefaultConfig.set(true)
    config.setFrom("$rootDir/config/detekt/detekt.yml")
    failOnSeverity.set(dev.detekt.gradle.extensions.FailOnSeverity.Error)
    parallel.set(true)
}

// 正式签名从根目录 keystore.properties 读取（gitignore，见 docs/04）；
// 文件缺失时回退 debug 签名，保证 clone 下来就能构建
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

ksp {
    // Room schema 历史存档（app/schemas），供迁移测试与版本对比
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.balsam.timetable"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.balsam.timetable"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "1.7.3-preview.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // 调试包保持全架构、不混淆，方便开发
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 优先正式签名；keystore.properties 缺失时回退 debug 签名（仅限本地调试）
            signingConfig = if (signingConfigs.any { it.name == "release" }) {
                signingConfigs.getByName("release")
            } else {
                logger.warn("keystore.properties 缺失，release 包使用 debug 签名，不可用于发版")
                signingConfigs.getByName("debug")
            }
        }
    }
    // 按 CPU 架构拆分：手机装 arm64 包可省去其余三份 OCR 原生库（约省 30MB）；
    // 跑 instrumented 测试时可加 -PdisableSplits 规避模拟器 ABI 安装冲突
    splits {
        abi {
            isEnable = !project.hasProperty("disableSplits")
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = true
        }
    }
    sourceSets {
        // Room 迁移测试：MigrationTestHelper 从 androidTest assets 读 schema 历史存档
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
        // 性能采样单独启用，避免设备计时干扰功能回归或在报告中产生跳过项。
        if (project.hasProperty("measureIndexes")) {
            getByName("androidTest").kotlin.srcDir("src/benchmark/java")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.material.icons.core)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)

    // 截图导入的 EXIF 方向读取（android.media 版在旧 API 上有历史 bug）
    implementation(libs.androidx.exifinterface)

    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    // 每日自动备份当前学期 JSON 到本机 Documents
    implementation(libs.work.runtime.ktx)

    implementation(libs.mlkit.text.recognition.chinese)
    implementation(libs.kotlinx.serialization.json)
    // 教务网导入：解析选课结果页 HTML
    implementation(libs.jsoup)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    // XlsxParser 的 XmlPullParser 在 JVM 单测里的实现（Android 上走框架自带实现）
    testImplementation(libs.kxml2)

    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // BOM 的平台约束不会自动传导到 androidTest 配置，需显式引入（ui-test-junit4 版本由它提供）
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
}
