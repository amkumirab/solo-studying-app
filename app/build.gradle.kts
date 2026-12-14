plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

// Keep in sync with Robolectric's SDK versions when upgrading it or adding test SDKs.
val robolectricSdkVersions = listOf(
  "7.0.0_r1-robolectric-r1-i7", // API 24
  "8.0.0_r4-robolectric-r1-i7", // API 26
  "16-robolectric-13921718-i7", // API 36
  "17-robolectric-15733970-i7", // API 37 (default when no test SDK is specified)
)
// Separate configurations prevent version conflict resolution from keeping only the newest SDK.
val robolectricSdkJars = robolectricSdkVersions.map { version ->
  configurations.detachedConfiguration(
    dependencies.create("org.robolectric:android-all-instrumented:$version"),
  ).apply { isTransitive = false }
}
// Keep SDK JARs outside the checkout: Robolectric 4.17's native loader mishandles URL-escaped paths.
val robolectricSdkCacheRoot = file(
  providers.gradleProperty("robolectricSdkCacheRoot").getOrElse(gradle.gradleUserHomeDir.absolutePath),
)
val robolectricSdkDirectory = robolectricSdkCacheRoot.resolve("solo-studying/robolectric-sdks")
val prepareRobolectricSdks = tasks.register<Sync>("prepareRobolectricSdks") {
  description = "Resolve Robolectric SDK JARs before starting Android unit tests."
  from(robolectricSdkJars)
  into(robolectricSdkDirectory)
}

android {
  namespace = "com.amkumirab.solostudying"
  compileSdk { version = release(37) }

  defaultConfig {
    applicationId = "com.amkumirab.solostudying"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  buildTypes {
    create("e2e") {
      initWith(getByName("debug"))
      applicationIdSuffix = ".e2e"
      versionNameSuffix = "-e2e"
      matchingFallbacks += "debug"
    }
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    isCoreLibraryDesugaringEnabled = true
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
  }
  sourceSets.named("test") {
    resources.directories.add("schemas")
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all { test ->
        // Robolectric 4.17 accesses SharedSecrets when simulating Android on JDK 17+.
        test.jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED")
        test.dependsOn(prepareRobolectricSdks)
        test.inputs.dir(robolectricSdkDirectory).withPathSensitivity(PathSensitivity.RELATIVE)
        test.systemProperty("robolectric.dependency.dir", robolectricSdkDirectory.absolutePath)
        test.testLogging {
          events("failed", "skipped")
          exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
      }
    }
  }
}

val roomSchemaDirectory = layout.projectDirectory.dir("schemas")
ksp {
  // The key/value overload accepts Windows paths containing spaces.
  arg("room.schemaLocation", roomSchemaDirectory.asFile.absolutePath)
}

tasks.withType<com.google.devtools.ksp.gradle.KspAATask>().configureEach {
  inputs.dir(roomSchemaDirectory).withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
  coreLibraryDesugaring(libs.desugar.jdk.libs)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.paging.common)
  implementation(libs.androidx.paging.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.paging)
  implementation(libs.androidx.room.runtime)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
}
