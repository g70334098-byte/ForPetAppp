import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

android {
    namespace = "com.baldong.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.baldong.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 288
        versionName = "1.0.288"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            debugSymbolLevel = "FULL"
        }
    }

    androidResources {
        localeFilters += listOf("ko")
    }

    val releaseStorePassword = System.getenv("KEYSTORE_STORE_PASSWORD")
        ?: localProperties.getProperty("KEYSTORE_STORE_PASSWORD")
        ?: ""
    val releaseKeyAlias = System.getenv("KEYSTORE_KEY_ALIAS")
        ?: localProperties.getProperty("KEYSTORE_KEY_ALIAS")
        ?: "baldong"
    val releaseKeyPassword = System.getenv("KEYSTORE_KEY_PASSWORD")
        ?: localProperties.getProperty("KEYSTORE_KEY_PASSWORD")
        ?: ""
    val releaseKeystoreFile = file("${rootProject.projectDir}/baldong-release-key.jks")
    val hasReleaseSigning = releaseKeystoreFile.exists() && releaseStorePassword.isNotBlank() && releaseKeyPassword.isNotBlank()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                debugSymbolLevel = "FULL"
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    implementation(libs.rootencoder.library)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.analytics)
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

// 🚀 릴리즈 빌드 자동화 (Gradle 9 Configuration Cache 100% 호환):
// - bundleRelease 완료 시 바탕화면의 기존 .aab 파일 자동 삭제 후 최신 발자국동행_v{versionName}.aab 1개만 유지
// - assembleRelease 완료 시 프로젝트 루트 발자국동행_앱_설치파일.apk 자동 갱신 (홈페이지 다운로드 연동)
abstract class ExportReleaseArtifactTask : DefaultTask() {
    @get:InputFile
    abstract val sourceFile: RegularFileProperty

    @get:OutputFile
    abstract val targetFile: RegularFileProperty

    @get:Input
    @get:Optional
    abstract val deleteOldExtension: Property<String>

    @get:Input
    @get:Optional
    abstract val cleanupDirPaths: ListProperty<String>

    @TaskAction
    fun exportArtifact() {
        val src = sourceFile.get().asFile
        val dst = targetFile.get().asFile
        dst.parentFile?.mkdirs()

        val ext = deleteOldExtension.orNull
        if (!ext.isNullOrBlank()) {
            val dirs = buildSet {
                dst.parentFile?.let { add(it) }
                cleanupDirPaths.orNull.orEmpty().forEach { add(File(it)) }
            }
            val dstCanonical = dst.canonicalFile
            dirs.filter { it.exists() && it.isDirectory }.forEach { dir ->
                dir.listFiles()?.forEach { file ->
                    if (file.isFile &&
                        (file.name.endsWith(ext, ignoreCase = true)) &&
                        (file.canonicalFile != dstCanonical)
                    ) {
                        if (file.delete()) {
                            println("🗑️ [기존 릴리즈 파일 자동 삭제] ${file.absolutePath}")
                        }
                    }
                }
            }
        }

        src.copyTo(dst, overwrite = true)
        println("✅ [릴리즈 파일 자동 내보내기 완료] ${dst.absolutePath}")
    }
}

val exportVersionName = android.defaultConfig.versionName ?: "1.0.278"
val exportUserHome = File(System.getProperty("user.home"))
val exportDesktopCandidates = listOf(
    File(exportUserHome, "OneDrive/Desktop"),
    File(exportUserHome, "OneDrive/바탕 화면"),
    File(exportUserHome, "Desktop")
)
val exportDesktopDir = exportDesktopCandidates.firstOrNull { it.exists() && it.isDirectory } ?: File(exportUserHome, "Desktop")

val copyReleaseAabToDesktop = tasks.register<ExportReleaseArtifactTask>("copyReleaseAabToDesktop") {
    group = "release"
    description = "Copies the signed release AAB to the Desktop and removes older AAB files."
    sourceFile.set(layout.buildDirectory.file("outputs/bundle/release/app-release.aab"))
    targetFile.set(File(exportDesktopDir, "발자국동행_v$exportVersionName.aab"))
    deleteOldExtension.set(".aab")
    cleanupDirPaths.set(exportDesktopCandidates.map { it.absolutePath })
    outputs.upToDateWhen { false }
}

val copyReleaseApkToWebsite = tasks.register<ExportReleaseArtifactTask>("copyReleaseApkToWebsite") {
    group = "release"
    description = "Copies the signed release APK to the website root for direct download."
    sourceFile.set(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
    targetFile.set(rootProject.layout.projectDirectory.file("발자국동행_앱_설치파일.apk"))
}

tasks.matching { it.name == "bundleRelease" }.configureEach {
    finalizedBy(copyReleaseAabToDesktop)
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy(copyReleaseApkToWebsite)
}
