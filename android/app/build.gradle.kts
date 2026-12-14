plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val supabasePublishableKey = providers.gradleProperty("supabasePublishableKey")
    .orElse(providers.environmentVariable("SUPABASE_PUBLISHABLE_KEY"))
    .getOrElse("")
val publishableKeyPattern = Regex("sb_publishable_[A-Za-z0-9_-]+")
val buildCommit = providers.exec {
    workingDir(rootDir.parentFile)
    commandLine("git", "rev-parse", "--short=12", "HEAD")
}.standardOutput.asText.map { it.trim() }
require(supabasePublishableKey.isEmpty() || supabasePublishableKey.matches(publishableKeyPattern)) {
    "Only a Supabase publishable key is accepted"
}

android {
    namespace = "com.lastpaycheck.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.lastpaycheck"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 15
        versionName = "2.3.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$supabasePublishableKey\"")
        buildConfigField("String", "GIT_COMMIT", "\"${buildCommit.get()}\"")
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        create("uiTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".uitest"
            matchingFallbacks += "debug"
        }
        create("hardwareTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".hardwaretest"
            matchingFallbacks += "debug"
        }
    }
    testBuildType = if (providers.gradleProperty("uiTestBuild").isPresent) {
        "uiTest"
    } else if (providers.gradleProperty("hardwareTestBuild").isPresent) {
        "hardwareTest"
    } else {
        "debug"
    }
    if (providers.gradleProperty("uiTestBuild").isPresent) {
        defaultConfig.testInstrumentationRunner = "com.lastpaycheck.app.uitest.UiTestRunner"
        defaultConfig.testInstrumentationRunnerArguments["package"] = "com.lastpaycheck.app.uitest"
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":data"))
    implementation(project(":domain"))
    implementation(project(":presentation"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.foundation)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.accessibility)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.hilt.testing)
    kspAndroidTest(libs.hilt.compiler)
}
