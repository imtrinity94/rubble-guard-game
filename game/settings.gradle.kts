pluginManagement { repositories { mavenCentral(); gradlePluginPortal(); if (System.getenv("ANDROID_HOME") != null) google() } }
dependencyResolutionManagement { repositories { mavenCentral(); if (System.getenv("ANDROID_HOME") != null) google() } }
rootProject.name = "RubbleGuard"
include(":core", ":desktop")
// the Android part needs the Android SDK; the game itself can be run and tested on a computer without it
if (System.getenv("ANDROID_HOME") != null) include(":android")
