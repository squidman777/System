plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
    id("com.google.devtools.ksp") version "2.2.21-2.0.4"
    id("androidx.room") version "2.7.2"
}

android {
    namespace = "com.me.system"
    compileSdk = 36
    testBuildType = "development"
    defaultConfig {
        applicationId = "com.me.system"
        minSdk = 30
        targetSdk = 36
        testInstrumentationRunner = "com.me.system.OwnerProbe"
        versionCode = 16
        versionName = "1.2.1-max"
    }
    buildTypes {
        create("development") {
            // CI-only signature for disposable emulator tests. Local development stays unsigned.
            initWith(getByName("release"))
            if (providers.gradleProperty("emulatorProbe").orNull == "true") {
                applicationIdSuffix = ".probe"
                signingConfig = signingConfigs.getByName("debug")
            }
            matchingFallbacks += "release"
        }
        create("candidate") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
        create("trial") {
            initWith(getByName("candidate"))
            applicationIdSuffix = ".trial"
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3:1.3.2")
    implementation("androidx.room:room-runtime:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
    implementation("org.tensorflow:tensorflow-lite:2.17.0")
    testImplementation("junit:junit:4.13.2")
}
