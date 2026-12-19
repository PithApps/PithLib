plugins {
	id("com.android.library")
}

android {
	namespace = "com.zariep.pithlib.backup"
	compileSdk = 37
	defaultConfig { minSdk = 21 }
	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}
}

kotlin { jvmToolchain(17) }
