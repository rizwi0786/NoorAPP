import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

android {
    namespace = "app.noor"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.noor"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        // Review Portal content feed (GitHub Pages), e.g. https://<user>.github.io/<repo>/content
        // Set noor.contentFeedUrl in gradle.properties. Empty = no remote updates.
        // Google Places key from local.properties (never committed). Empty = OpenStreetMap only.
        val placesKey = rootProject.file("local.properties").takeIf { it.exists() }
            ?.readLines()?.firstOrNull { it.startsWith("GOOGLE_PLACES_KEY=") }?.substringAfter("=")?.trim().orEmpty()
        buildConfigField("String", "GOOGLE_PLACES_KEY", "\"$placesKey\"")
        buildConfigField("String", "CONTENT_FEED_URL", "\"${(project.findProperty("noor.contentFeedUrl") as String?).orEmpty()}\"")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // Shows imported-but-unreviewed content, clearly badged "Pending review",
            // so the team and reviewers can evaluate the corpus on device.
            buildConfigField("boolean", "ALLOW_UNREVIEWED_CONTENT", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Content policy (07 §4): release builds display VERIFIED records only.
            buildConfigField("boolean", "ALLOW_UNREVIEWED_CONTENT", "false")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all { t ->
            val shots = (project.findProperty("noor.shots") ?: "false").toString()
            t.systemProperty("noor.shots", shots)
            t.systemProperty("noor.live", (project.findProperty("noor.live") ?: "false").toString())
            // Design-shot options (wallpaper renders): -Pnoor.shots.specs=… / .palette / .only
            for (k in listOf("noor.shots.specs", "noor.shots.palette", "noor.shots.only")) {
                project.findProperty(k)?.let { t.systemProperty(k, it.toString()) }
            }
            t.testLogging.showStandardStreams = project.findProperty("noor.live") == "true"
            if (shots != "true") t.exclude("**/*Shots*")
        }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":core:domain"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.androidx.compiler)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.services.location)
    implementation(libs.glance.appwidget)
    implementation(libs.androidx.exifinterface)
    implementation(libs.glance.material3)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    // Off-device screenshots of the Night Clock (run with -Pnoor.shots=true).
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.truth)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
