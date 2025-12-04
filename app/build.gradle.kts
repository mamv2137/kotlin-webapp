import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// Cargar propiedades desde local.properties
val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

android {
    namespace = "com.example.testapp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.testapp"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        
        // Configuración de la webapp desde local.properties
        // Estos valores NO se suben a git ya que local.properties está en .gitignore
        buildConfigField("String", "WEBAPP_LOGIN_URL", "\"${localProperties.getProperty("WEBAPP_LOGIN_URL", "")}\"")
        buildConfigField("String", "WEBAPP_API_KEY", "\"${localProperties.getProperty("WEBAPP_API_KEY", "")}\"")
        buildConfigField("String", "WEBAPP_BASE_URL", "\"${localProperties.getProperty("WEBAPP_BASE_URL", "")}\"")
        buildConfigField("String", "WEBAPP_CLIENT_USERNAME", "\"${localProperties.getProperty("WEBAPP_CLIENT_USERNAME", "")}\"")
        buildConfigField("String", "WEBAPP_PASSWORD", "\"${localProperties.getProperty("WEBAPP_PASSWORD", "")}\"")
        buildConfigField("String", "WEBAPP_USER_ID", "\"${localProperties.getProperty("WEBAPP_USER_ID", "")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)
    
    // Gson para parsear JSON
    implementation("com.google.code.gson:gson:2.10.1")
    
    // Coroutines para operaciones asíncronas
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}