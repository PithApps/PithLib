plugins {
	id("com.android.application")
}

android {
	namespace = "com.zariep.pithapp"
	compileSdk = 37

	defaultConfig {
		applicationId = "com.zariep.pithapp"
		minSdk = 21
		targetSdk = 37
		versionCode = 1
		versionName = "0.1"
	}

	buildTypes {
		release {
			isMinifyEnabled = true
			isShrinkResources = true
			proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
			signingConfig = signingConfigs.getByName("debug")
		}
	}
	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}
}

kotlin { jvmToolchain(17) }

dependencies {
	implementation("com.zariep.pithlib:settings")
}
