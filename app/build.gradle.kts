plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.medcheck.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.medcheck.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 24
        versionName = "2.86"
        // App 名称自动带上版本号（如"药记 v1.5"），升版本只改上面的 versionName
        resValue("string", "app_name", "药记 v${versionName}")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // 强制源码与编译使用 UTF-8，避免中文被系统默认编码搞乱（乱码）
        encoding = "UTF-8"
    }

    kotlinOptions {
        jvmTarget = "17"
        // 让 Kotlin 编译器强制按 UTF-8 读取源码，防止中文乱码
        freeCompilerArgs += listOf("-Xutf8")
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Compose 主界面
    implementation(platform("androidx.compose:compose-bom:2024.11.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // JSON 记录存储
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // 拍照打卡：CameraX 应用内预览 + 拍照（1.4.x 稳定版，兼容 compileSdk 35）
    val cameraxVersion = "1.4.2"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")
    testImplementation(kotlin("test"))
}
