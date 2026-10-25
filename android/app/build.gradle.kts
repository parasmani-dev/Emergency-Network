plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "org.emergencynetwork.app"
    compileSdk = 34
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "org.emergencynetwork.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "0.11.0-visible-clauses"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
            applicationIdSuffix = ".integrated"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
    }
    sourceSets.getByName("main").jniLibs.directories.add("build/rustJniLibs")
    packaging { jniLibs.keepDebugSymbols += "**/libemergency_native.so" }
}

val verifyNativeLibraries by tasks.registering {
    doLast {
        listOf("arm64-v8a", "x86_64").forEach { abi ->
            val library = layout.buildDirectory.file("rustJniLibs/$abi/libemergency_native.so").get().asFile
            check(library.isFile && library.length() > 0) {
                "Native library missing for $abi. Run python scripts/build_native.py from the repository root first."
            }
        }
    }
}
tasks.named("preBuild").configure { dependsOn(verifyNativeLibraries) }

dependencies {
    implementation(files("libs/zxing-core-3.5.3.jar"))
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
