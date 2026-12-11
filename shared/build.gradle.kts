import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("app.cash.sqldelight")
    id("org.jetbrains.kotlinx.kover")
}

kotlin {
    android {
        namespace = "com.coffeedial.shared"
        compileSdk = 37
        minSdk = 26
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        withHostTestBuilder {}
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "CoffeeDialShared"
            isStatic = true
            linkerOpts("-lsqlite3", "-framework", "CoreBluetooth")
        }
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }
    sourceSets {
        androidMain { kotlin.srcDir("src/mobileMain/kotlin") }
        iosMain { kotlin.srcDir("src/mobileMain/kotlin") }
        commonMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.8.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.components.uiToolingPreview)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("app.cash.sqldelight:runtime:2.4.0")
            implementation("app.cash.sqldelight:coroutines-extensions:2.4.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
            @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
            implementation(compose.uiTest)
        }
        androidMain.dependencies {
            implementation(compose.uiTooling)
            implementation("app.cash.sqldelight:android-driver:2.4.0")
            implementation("androidx.activity:activity-compose:1.13.0")
            implementation("androidx.credentials:credentials:1.3.0")
            implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
            implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
        }
        getByName("androidHostTest").dependencies {
            implementation("app.cash.sqldelight:sqlite-driver:2.4.0")
        }
        iosMain.dependencies { implementation("app.cash.sqldelight:native-driver:2.4.0") }
    }
}

sqldelight {
    databases {
        create("CoffeeDatabase") {
            packageName.set("com.coffeedial.database")
            verifyMigrations.set(true)
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
        }
    }
}
