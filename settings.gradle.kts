pluginManagement {
	repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
	repositories { google(); mavenCentral() }
}
rootProject.name = "PithLib"
include(":theme", ":backup", ":settings", ":utils")
