import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.karina.calles"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.karina.calles"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        val supabaseProperties = Properties().apply {
            val secretsFile = rootProject.file("secrets.properties")
            if (secretsFile.exists()) secretsFile.inputStream().use(::load)
        }
        fun propertyForBuildConfig(name: String): String =
            supabaseProperties.getProperty(name, "")
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")

        buildConfigField("String", "SUPABASE_URL", "\"${propertyForBuildConfig("SUPABASE_URL")}\"")
        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            "\"${propertyForBuildConfig("SUPABASE_PUBLISHABLE_KEY")}\"",
        )

    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("com.google.android.gms:play-services-location:21.4.0")
    implementation("org.maplibre.gl:android-sdk:11.8.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
