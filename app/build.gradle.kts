plugins {
    id("com.android.application")
    kotlin("android")
}
android {
    namespace = "air.podium.studio"
    compileSdk = 35
    defaultConfig {
        applicationId = "air.podium.studio"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.gradleProperty("studioCode").get().toInt()
        versionName = providers.gradleProperty("studioVersion").get()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { buildConfig = true }
    flavorDimensions += "distribution"
    productFlavors {
        create("standalone") {
            dimension = "distribution"
            buildConfigField("boolean", "BRANDED_EXPORT", "false")
        }
        create("podiumAir") {
            dimension = "distribution"
            buildConfigField("boolean", "BRANDED_EXPORT", "true")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
    }
}
kotlin { jvmToolchain(17) }
dependencies { implementation(project(":engine")) }
