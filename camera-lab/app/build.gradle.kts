plugins { id("com.android.application") }
android {
    namespace = "io.joyboy.neo10cameralab"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.joyboy.neo10cameralab"
        minSdk = 30
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
