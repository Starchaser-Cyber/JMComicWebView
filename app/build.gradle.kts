import org.jetbrains.kotlin.gradle.dsl.JvmTarget

import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.starchaser.jmclient"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }


    // 签名凭据从环境变量或 local.properties 读取，不硬编码。
    // 缺失时 release 走 debug 签名并给出警告（CI 环境应通过环境变量注入）。
    signingConfigs {
        create("release") {
            // local.properties 里的 jm.keystore（可选）
            val localProps = Properties().apply {
                val lp = rootProject.file("local.properties")
                if (lp.exists()) lp.inputStream().use { s -> load(s) }
            }
            val ksPath = (findProperty("jm.keystore") as String?)
                ?: System.getenv("JM_KEYSTORE")
                ?: localProps.getProperty("jm.keystore")
            val ksPass = (findProperty("jm.keystore.pass") as String?)
                ?: System.getenv("JM_KEYSTORE_PASS")
            val keyAlias = (findProperty("jm.key.alias") as String?)
                ?: System.getenv("JM_KEY_ALIAS")
            val keyPass = (findProperty("jm.key.pass") as String?)
                ?: System.getenv("JM_KEY_PASS")

            if (ksPath != null && ksPass != null && keyAlias != null && keyPass != null) {
                storeFile = file(ksPath)
                storePassword = ksPass
                this.keyAlias = keyAlias
                this.keyPassword = keyPass
            } else {
                logger.warn(
                    "[jm-client] 未找到签名配置（jm.keystore / JM_KEYSTORE 等），" +
                        "release 将使用 debug 签名。正式发布请通过环境变量注入。"
                )
                // 回退到 debug 签名，保证构建不中断
                val dbg = signingConfigs.getByName("debug")
                storeFile = dbg.storeFile
                storePassword = dbg.storePassword
                this.keyAlias = dbg.keyAlias
                this.keyPassword = dbg.keyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "io.github.starchaser.jmclient"
        minSdk = 29
        targetSdk = 37
        versionCode = 21
        versionName = "27.3.2"
    }

    // 测试进程在 Windows 上启动失败（ClassNotFoundException: Files），
    // 原因是系统 PATH 里有含空格的项（C:\Program Files\WSL\ 等），
    // Gradle 把它们拼进 classpath 后被命令行拆断。
    //
    // 解法：给测试进程一个过滤掉含空格项的 PATH。
    // 如果仍然失败，说明问题在 Gradle 拼 classpath 的方式，
    // 需要把 JDK/Gradle 装到无空格路径（当前 D:\JM\toolchain 已满足）。
    tasks.withType<Test>().configureEach {
        val cleanPath = System.getenv("PATH")
            ?.split(File.pathSeparator)
            ?.filter { it.isNotBlank() && !it.contains(" ") }
            ?.joinToString(File.pathSeparator)
            .orEmpty()
        environment("PATH", cleanPath)
        environment("CLASSPATH", "")
        maxHeapSize = "1g"
        testLogging {
            events("failed")
            showStandardStreams = false
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)

    testImplementation(libs.junit)

    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
