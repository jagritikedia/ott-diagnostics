plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    `maven-publish`
}

val sdkGroupId: String = providers.gradleProperty("SDK_GROUP_ID").get()
val sdkArtifactId: String = providers.gradleProperty("SDK_ARTIFACT_ID").get()
val sdkVersion: String = providers.gradleProperty("SDK_VERSION").get()

group = sdkGroupId
version = sdkVersion

android {
    namespace = "com.ott.diagnostics"
    compileSdk = 35

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // Libraries are not minified here; the host app shrinks them.
            // proguard-rules.pro is applied to the SDK's own release unit-test/AAR checks only.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            // Allows android.* stubs to return defaults in pure-JVM tests instead of throwing.
            isReturnDefaultValues = true
        }
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

kotlin {
    jvmToolchain(17)
    explicitApi() // Every public declaration must state its visibility and return type.
}

ksp {
    // Exported Room schemas are committed and used by MigrationTestHelper.
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.generateKotlin", "true")
}

dependencies {
    // Coroutines. `core` is `api` because the public surface exposes Flow/StateFlow types,
    // so consumers (host app, RN module) must see them at compile time.
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Room - local event queue
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // WorkManager - background sync
    implementation(libs.androidx.work.runtime.ktx)

    // Media3 - compileOnly so the SDK compiles against, but never bundles or pins,
    // the version used by the host OTT app. The host app must provide Media3 at runtime
    // if (and only if) it uses Media3PlayerAdapter.
    compileOnly(libs.androidx.media3.common)
    compileOnly(libs.androidx.media3.exoplayer)

    // Firebase Firestore - versions governed by the BoM
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore.ktx)

    // Unit tests (JVM)
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.mockk.agent)
    testImplementation(libs.mockk.agent.jvm)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.media3.common)
    testImplementation(libs.androidx.media3.exoplayer)
}

// Publishes com.ott.diagnostics:diagnostics-sdk:0.1.0 to ~/.m2 (mavenLocal()).
// Run: ./gradlew :diagnostics-sdk:publishReleasePublicationToMavenLocal
afterEvaluate {
    publishing {
        publications {
            register<MavenPublication>("release") {
                from(components["release"])
                groupId = sdkGroupId
                artifactId = sdkArtifactId
                version = sdkVersion

                pom {
                    name.set("OTT Diagnostics SDK")
                    description.set(
                        "Player-agnostic playback, device and network diagnostics SDK for " +
                            "Android OTT apps with offline-first reporting to Firebase Firestore.",
                    )
                }
            }
        }
        repositories {
            mavenLocal()
        }
    }
}
