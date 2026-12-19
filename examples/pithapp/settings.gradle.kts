pluginManagement {
	repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
	repositories { google(); mavenCentral() }
}
rootProject.name = "pithapp"
include(":app")

// PithLib's root is two folders up.
// In a real app this is the PithLib submodule folder.
includeBuild("../..")
