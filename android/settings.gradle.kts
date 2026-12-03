pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("androidx\\..*")
                includeGroup("com.google.testing.platform")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("androidx\\..*")
                includeGroup("com.google.testing.platform")
                includeGroup("com.google.android.apps.common.testing.accessibility.framework")
                includeGroup("com.google.android.material")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "LAST-PAYCHECK"
include(":app", ":domain", ":data", ":presentation")
