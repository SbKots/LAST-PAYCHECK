import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val signingProperties = Properties().apply {
    val source = rootProject.file("keystore.properties")
    if (source.isFile) source.reader(Charsets.UTF_8).use { load(it) }
}
fun signingValue(environment: String, property: String): String? =
    providers.environmentVariable(environment).orNull?.takeIf { it.isNotBlank() }
        ?: signingProperties.getProperty(property)?.takeIf { it.isNotBlank() }
val releaseStoreFile = signingValue("RELEASE_STORE_FILE", "storeFile")
val releaseStorePassword = signingValue("RELEASE_STORE_PASSWORD", "storePassword")
val releaseKeyAlias = signingValue("RELEASE_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = signingValue("RELEASE_KEY_PASSWORD", "keyPassword")
val signingValues = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
)
require(signingValues.all { it == null } || signingValues.none { it == null }) {
    "Release signing requires all four RELEASE_* inputs or a complete keystore.properties"
}
val releaseSigningReady = signingValues.none { it == null }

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
        versionCode = 16
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$supabasePublishableKey\"")
        buildConfigField("String", "GIT_COMMIT", "\"\"")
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

    signingConfigs {
        if (releaseSigningReady) {
            create("production") {
                storeFile = rootProject.file(requireNotNull(releaseStoreFile))
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        getByName("debug") {
            buildConfigField("String", "GIT_COMMIT", "\"${buildCommit.get()}\"")
        }
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (releaseSigningReady) signingConfig = signingConfigs.getByName("production")
        }
        create("releaseSmoke") {
            initWith(getByName("release"))
            applicationIdSuffix = ".releasesmoke"
            versionNameSuffix = "-qa"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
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

val validateReleaseInputs by tasks.registering {
    doLast {
        require(supabasePublishableKey.matches(publishableKeyPattern)) {
            "Release requires SUPABASE_PUBLISHABLE_KEY or supabasePublishableKey"
        }
        if (releaseSigningReady) {
            require(rootProject.file(requireNotNull(releaseStoreFile)).isFile) {
                "Release keystore does not exist"
            }
        }
    }
}
val validateReleaseSigning by tasks.registering {
    doLast {
        require(
            releaseSigningReady || providers.gradleProperty("allowUnsignedRelease").orNull == "true"
        ) {
            "Release signing is missing. Supply all four RELEASE_* inputs. " +
                "For unsigned audit only, explicitly use -PallowUnsignedRelease=true."
        }
    }
}

tasks.matching { it.name in setOf("preReleaseBuild", "preReleaseSmokeBuild") }.configureEach {
    dependsOn(validateReleaseInputs)
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(validateReleaseSigning)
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
