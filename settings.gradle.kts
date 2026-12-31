pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    maven {
      url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    gradlePluginPortal()
    mavenCentral()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    maven {
      url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    maven {
      url = uri("https://download.agora.io/maven/")
      content {
        includeGroupByRegex("io\\.agora.*")
      }
    }
    mavenCentral()
  }
}

rootProject.name = "Morgan"

include(":app")
include(":desktop-ludo")
