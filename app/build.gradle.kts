import com.android.build.gradle.internal.tasks.L8DexDesugarLibTask

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.kover)
}

android {
    namespace = "com.modernsmbsync"
    compileSdk {
        // Compose BOM 2026.11.01 requires API 37.1+
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // Store identity (spec 003); the Kotlin namespace stays com.modernsmbsync.
        applicationId = "io.github.xlerate.simplesmbsync"
        minSdk = 24
        targetSdk = 36
        // Set by the release workflow from the tag: -PversionName=1.2.3 -PversionCode=1002003
        versionCode = providers.gradleProperty("versionCode").getOrElse("1").toInt()
        versionName = providers.gradleProperty("versionName").getOrElse("0.0.0-dev")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // Upload key from the release workflow (SIGNING_* env vars); without them release builds stay unsigned.
    val signingEnv =
        listOf("SIGNING_STORE_FILE", "SIGNING_STORE_PASSWORD", "SIGNING_KEY_ALIAS", "SIGNING_KEY_PASSWORD")
            .associateWith { providers.environmentVariable(it).orNull }
    val releaseSigning =
        if (signingEnv.values.all { !it.isNullOrEmpty() }) {
            signingConfigs.create("release") {
                storeFile = file(signingEnv.getValue("SIGNING_STORE_FILE")!!)
                storePassword = signingEnv.getValue("SIGNING_STORE_PASSWORD")
                keyAlias = signingEnv.getValue("SIGNING_KEY_ALIAS")
                keyPassword = signingEnv.getValue("SIGNING_KEY_PASSWORD")
            }
        } else {
            null
        }

    buildTypes {
        debug {
            // Device tests against the README's Samba container: -PsmbTestPort=1445
            buildConfigField("int", "SMB_TEST_PORT", providers.gradleProperty("smbTestPort").getOrElse("445"))
            // Release gate: Samba device tests fail instead of skipping when the server is unreachable.
            buildConfigField("boolean", "REQUIRE_SAMBA", providers.gradleProperty("requireSamba").isPresent.toString())
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("int", "SMB_TEST_PORT", "445")
            buildConfigField("boolean", "REQUIRE_SAMBA", "false")
            releaseSigning?.let { signingConfig = it }
        }
        // Release R8 rules with debug signing, so device tests can run against shrunk code: -PtestMinified
        create("minifiedDebug") {
            initWith(getByName("debug"))
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-minified-debug-rules.pro",
            )
            testProguardFiles("proguard-test-rules.pro")
            matchingFallbacks += "debug"
        }
    }
    if (providers.gradleProperty("testMinified").isPresent) testBuildType = "minifiedDebug"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        baseline = file("lint-baseline.xml")
        // Versions are pinned in gradle/libs.versions.toml (research.md R12); upstream releases must not break the build.
        disable += setOf("NewerVersionAvailable", "GradleDependency", "AndroidGradlePluginVersion")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    sourceSets {
        getByName("main") {
            kotlin.directories.add("src/main/kotlin")
        }
        getByName("test") {
            kotlin.directories.add("src/sharedTest/kotlin")
        }
        getByName("androidTest") {
            kotlin.directories.add("src/sharedTest/kotlin")
        }
    }
}

// -PtestMinified: the instrumentation APK ships its own, separately shrunk copy of the desugared j$ library
// (androidx.test uses java.time), and at runtime it shadows the app's copy. Without the app's desugar keep
// rules the app crashes with NoSuchMethodError on j$ members (e.g. DateTimeFormatter.ofPattern).
tasks.withType<L8DexDesugarLibTask>().matching { it.name == "l8DexDesugarLibMinifiedDebugAndroidTest" }.configureEach {
    val appL8 = tasks.named<L8DexDesugarLibTask>("l8DexDesugarLibMinifiedDebug")
    val appRules = appL8.flatMap { it.keepRules }
    inputs.file(appRules)
    keepRulesConfigurations.addAll(appRules.map { listOf(it.asFile.readText()) })
}

kotlin {
    jvmToolchain(17)
}

room {
    schemaDirectory("$projectDir/schemas")
}

kover {
    currentProject {
        // Coverage is collected from testDebugUnitTest and sambaTest; the `critical` variant scopes the 80% gate.
        copyVariant("critical", "debug")
    }
    reports {
        variant("critical") {
            filters {
                includes {
                    classes("com.modernsmbsync.domain.*", "com.modernsmbsync.data.smb.*")
                }
            }
            verify {
                rule("Critical-path line coverage") {
                    minBound(80)
                }
            }
        }
    }
}

tasks.named("koverVerify") { dependsOn("koverVerifyCritical") }

val sambaTestPattern = "com/modernsmbsync/integration/samba/**"

tasks.withType<Test>().matching { it.name.endsWith("UnitTest") }.configureEach {
    exclude(sambaTestPattern)
}

// Robolectric's SDK 36 sandbox requires a Java 21 runtime; bytecode stays at the Java 17 toolchain.
val testJavaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(21) }
tasks.withType<Test>().configureEach {
    javaLauncher = testJavaLauncher
}

val sambaTest = tasks.register<Test>("sambaTest") {
    description = "Runs SmbGateway integration tests against the Samba container (requires Docker)."
    group = "verification"
    val unitTest = tasks.named<Test>("testDebugUnitTest")
    testClassesDirs = files(unitTest.map { it.testClassesDirs })
    classpath = files(unitTest.map { it.classpath })
    dependsOn(unitTest.map { it.dependsOn })
    include(sambaTestPattern)
    useJUnit()
    systemProperty("samba.dockerfile.dir", rootProject.layout.projectDirectory.dir("testing/samba").asFile.absolutePath)
    failOnNoDiscoveredTests = false
    // Kover only instruments variant unit-test tasks, so attach its JVM agent here with a separate report.
    dependsOn("koverFindJar")
    jvmArgumentProviders.add(
        KoverAgentArgs(
            agentJar = layout.buildDirectory.file(
                "kover/kover-jvm-agent-${libs.versions.kover.get()}.jar",
            ).get().asFile,
            argsFile = temporaryDir.resolve("kover-agent.args"),
            report = layout.buildDirectory.file("kover/bin-reports/sambaTest.ic").get().asFile,
        ),
    )
}

val sambaCoverage = sambaTest.map { task ->
    task.jvmArgumentProviders.filterIsInstance<KoverAgentArgs>().single().report
}

kover {
    reports {
        variant("debug") { additionalBinaryReports.add(sambaCoverage) }
        variant("critical") { additionalBinaryReports.add(sambaCoverage) }
    }
}

class KoverAgentArgs(
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) val agentJar: File,
    @get:Internal val argsFile: File,
    @get:OutputFile val report: File,
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> {
        report.delete()
        argsFile.writeText(
            listOf(
                "report.file=${report.absolutePath}",
                "exclude=android.*",
                "exclude=com.android.*",
                "exclude=jdk.internal.*",
            )
                .joinToString("\n"),
        )
        return listOf("-javaagent:${agentJar.absolutePath}=file:${argsFile.absolutePath}")
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.navigation.compose)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.core.ktx)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.exifinterface)
    implementation(libs.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.smbj)
    // Pinned above smbj's transitive 1.85.2 for security fixes.
    implementation(libs.bouncycastle.prov)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
    testImplementation(libs.robolectric)
    testImplementation(libs.testcontainers)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.test.ext.junit.ktx)
    testImplementation(libs.room.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.navigation.testing)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.compose.ui.test.junit4.accessibility)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit.ktx)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.turbine)
    androidTestImplementation(libs.mockk.android)
    // Installs the test DocumentsProvider APK before device tests (SAF tests, T040/T044).
    androidTestUtil(
        files(rootProject.file("testdocprovider/build/outputs/apk/debug/testdocprovider-debug.apk"))
            .builtBy(":testdocprovider:assembleDebug"),
    )

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
