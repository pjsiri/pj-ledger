plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.pj.ledger"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.pj.ledger"
        minSdk = 28
        targetSdk = 37
        versionCode = 19
        versionName = "1.16"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // AGP 9 packageScope optimization mis-repackaged kotlin.sequences subclasses,
            // causing an IllegalAccessError at launch on ART.
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    // Lint and Room's compiler resolve separately from the Gradle plugin classpath.
    constraints {
        add("androidLintTool", libs.tooling.bcprov)
        add("androidLintTool", libs.tooling.bcpkix)
        add("androidLintTool", libs.tooling.guava)
        add("androidLintTool", libs.tooling.httpclient)
        add("androidLintTool", libs.tooling.lang)
        add("ksp", libs.tooling.guava)
    }

    implementation(libs.work)
    implementation(libs.google.auth)
    implementation(libs.serialization.json)
    implementation(libs.biometric)
    // Keep Fragment explicit for the Activity Result and biometric flows.
    implementation(libs.androidx.fragment)
    implementation(libs.nimbus)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    androidTestImplementation(libs.room.testing)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.compose)
    implementation(libs.viewmodel)
    implementation(libs.navigation.compose)
    implementation(libs.preferences)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}