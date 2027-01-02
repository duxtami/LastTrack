plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "org.osmlocal.plans"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("main") {
        java.srcDirs(
            rootProject.file("third_party/my-osm/upstream/apk/android/app/src/main/java"),
            rootProject.file("third_party/my-osm/plugins/app/src/main/java"),
            rootProject.file("third_party/my-osm/plugins/filesystem/src/main/java"),
        )
        java.exclude("org/osmlocal/plans/MainActivity.java")
    }
}

dependencies {
    api("com.capacitorjs:core:6.2.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment:1.8.5")
}
