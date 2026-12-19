// Keep these versions equal to the ones used by the apps that includeBuild() this project. most Pith apps would use lastest available android libraries
plugins {
	id("com.android.library") version "9.5.0" apply false
	id("org.jetbrains.kotlin.android") version "2.5.0" apply false
}

subprojects { group = "com.zariep.pithlib" }
