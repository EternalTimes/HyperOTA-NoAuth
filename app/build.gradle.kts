import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.agp.app)
}

val javaVersion = providers.gradleProperty("moduleJavaVersion").getOrElse("21")

android {
    namespace = "com.tiramisuccat.hyperotanoauth"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.3.0"

        // DexKit 原生库只保留 arm64，HyperOS 设备均为 arm64
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            }
    }

    sourceSets {
        getByName("main") { kotlin.srcDirs("src/main/kotlin") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(javaVersion)
        targetCompatibility = JavaVersion.toVersion(javaVersion)
    }

    packaging {
        resources {
            merges += "META-INF/xposed/*"
            excludes += "**"
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(javaVersion))
    }
}

dependencies {
    compileOnly(libs.libxposed.api)
    // Apache-2.0 / LGPL-3.0 双许可，本项目按 Apache-2.0 使用
    implementation(libs.dexkit)
}
