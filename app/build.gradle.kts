import org.gradle.testing.jacoco.plugins.JacocoTaskExtension

plugins {
    id("com.android.application")
    jacoco
}

android {
    namespace = "com.vanipy.sapi"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vanipy.sapi"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    buildTypes {
        debug {
            // The unit-test run has to record coverage at all, or the report is skipped and the
            // gate verifies nothing.
            enableUnitTestCoverage = true
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Local-only JVM tests (Robolectric); never shipped in the APK.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
}

// Robolectric defines the app's classes in its own sandbox classloader, which reports no source
// location; without this every class a Robolectric test exercises is measured as if it never ran.
// jdk.internal.* is out because the JDK's loader is not this app's code.
tasks.withType<Test>().configureEach {
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

jacoco { toolVersion = "0.8.12" }

// The measured classes are the ones the build actually writes, read from the jar rather than a
// guessed intermediate path. R and BuildConfig are generated from the manifest and resources, not
// written in this repo, so they are the only classes left out.
val measuredClasses: FileCollection
    get() {
        val jar = file("$buildDir/intermediates/runtime_app_classes_jar/debug/bundleDebugClassesToRuntimeJar/classes.jar")
        val tree = if (jar.exists()) zipTree(jar) else fileTree("$buildDir/intermediates/javac/debug/compileDebugJavaWithJavac/classes")
        return tree.matching {
            include("com/vanipy/sapi/**")
            exclude("**/R.class", "**/R\$*.class", "**/BuildConfig.class")
        }
    }

tasks.register<JacocoReport>("jacocoTestReport") {
    dependsOn("testDebugUnitTest")
    classDirectories.setFrom(files(measuredClasses))
    sourceDirectories.setFrom(files("src/main/java"))
    // Both layouts AGP has used for the unit-test execution data, listed together: an empty
    // executionData set makes the report task skip silently, which reads as "nothing to report".
    executionData.setFrom(
        fileTree(buildDir) {
            include("outputs/unit_test_code_coverage/debugUnitTest/**/*.exec")
            include("jacoco/testDebugUnitTest.exec")
        }
    )
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(true)
    }
}
