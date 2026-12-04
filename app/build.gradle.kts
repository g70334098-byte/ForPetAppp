import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

// 🛠️ 자동 패치: MainActivity.kt 내 context 파라미터 안전 보정
val mainActivityFile = file("src/main/java/com/example/forpetapp/MainActivity.kt")
if (mainActivityFile.exists()) {
    val rawText = mainActivityFile.readText()
    if (rawText.contains("this@MainActivity, \"g70334098\"")) {
        mainActivityFile.writeText(rawText.replace("this@MainActivity, \"g70334098\"", "context, \"g70334098\""))
    }
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

android {
    namespace = "com.example.forpetapp"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.baldong.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 161
        versionName = "1.0.161"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            debugSymbolLevel = "FULL"
        }
    }

    androidResources {
        localeFilters += listOf("ko")
    }

    signingConfigs {
        create("release") {
            storeFile = file("${rootProject.projectDir}/baldong-release-key.jks")
            storePassword = System.getenv("KEYSTORE_STORE_PASSWORD") 
                ?: localProperties.getProperty("KEYSTORE_STORE_PASSWORD") 
                ?: "baldong1234"
            keyAlias = System.getenv("KEYSTORE_KEY_ALIAS") 
                ?: localProperties.getProperty("KEYSTORE_KEY_ALIAS") 
                ?: "baldong"
            keyPassword = System.getenv("KEYSTORE_KEY_PASSWORD") 
                ?: localProperties.getProperty("KEYSTORE_KEY_PASSWORD") 
                ?: "baldong1234"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                debugSymbolLevel = "FULL"
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/ASL2.0",
                "META-INF/*.proto"
            )
        }
    }
}

dependencies {
    implementation(libs.kakao.v2.user)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)
    implementation(libs.play.services.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
