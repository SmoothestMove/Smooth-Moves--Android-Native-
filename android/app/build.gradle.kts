import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

val baseAppId = "com.smoothmoves.app"

android {
    namespace = baseAppId
    compileSdk = 36

    defaultConfig {
        applicationId = baseAppId
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val keystorePath = System.getenv("SMOOTH_MOVES_KEYSTORE_PATH")
        if (!keystorePath.isNullOrBlank()) {
            create("releaseSigning") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("SMOOTH_MOVES_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SMOOTH_MOVES_KEY_ALIAS")
                keyPassword = System.getenv("SMOOTH_MOVES_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "true")
        }
        create("staging") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            matchingFallbacks += listOf("release", "debug")
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("releaseSigning")?.let {
                signingConfig = it
            } ?: run {
                if (providers.gradleProperty("signReleaseWithDebugKey").orNull == "true") {
                    signingConfig = signingConfigs.getByName("debug")
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.appcheck.playintegrity)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.zxing.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    debugImplementation(libs.firebase.appcheck.debug)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

abstract class VerifyVariantFirebaseConfigTask : DefaultTask() {
    @get:Input
    abstract val variantName: Property<String>

    @get:Input
    abstract val expectedApplicationId: Property<String>

    @get:Input
    @get:Optional
    abstract val expectedProjectId: Property<String>

    @get:Input
    abstract val forbiddenProjectIds: SetProperty<String>

    @get:Input
    abstract val forbidDemoPrefix: Property<Boolean>

    @get:Input
    abstract val requireFilePresent: Property<Boolean>

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val configFile: RegularFileProperty

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val forbiddenSharedConfigFile: RegularFileProperty

    @get:Input
    abstract val siblingConfigPaths: MapProperty<String, String>

    @get:Internal
    abstract val projectRootDir: Property<File>

    @TaskAction
    fun verify() {
        val sharedFile = forbiddenSharedConfigFile.orNull?.asFile
        if (sharedFile != null && sharedFile.exists()) {
            throw GradleException(
                "Shared src/main/google-services.json is forbidden (contract §9, G37). " +
                    "Place environment-specific files in src/debug, src/staging, and src/release.",
            )
        }

        val variant = variantName.get()
        val file = configFile.orNull?.asFile
        if (file == null || !file.exists()) {
            if (requireFilePresent.get()) {
                throw GradleException(
                    "Missing src/$variant/google-services.json for variant '$variant' " +
                        "(expected applicationId '${expectedApplicationId.get()}').",
                )
            } else {
                logger.lifecycle(
                    "verifyFirebaseConfig [$variant]: src/$variant/google-services.json not present yet; " +
                        "skipping until owner provisions Firebase project (pass -PrequireFirebaseConfig=true to enforce).",
                )
                return
            }
        }

        val parsed = parseGoogleServices(file)
        val projectId = parsed.first
        val packageNames = parsed.second

        val expectedProj = expectedProjectId.orNull
        if (!expectedProj.isNullOrBlank() && projectId != expectedProj) {
            throw GradleException(
                "Variant '$variant' google-services.json has project_id '$projectId', " +
                    "expected '$expectedProj' (contract §9, G37).",
            )
        }

        if (forbidDemoPrefix.get() && projectId.startsWith("demo-")) {
            throw GradleException(
                "Variant '$variant' must not use an emulator 'demo-*' Firebase project ('$projectId').",
            )
        }

        if (projectId in forbiddenProjectIds.get()) {
            throw GradleException(
                "Variant '$variant' uses forbidden Firebase project_id '$projectId' from another environment.",
            )
        }

        val expectedAppId = expectedApplicationId.get()
        if (expectedAppId !in packageNames) {
            throw GradleException(
                "Variant '$variant' google-services.json client packages $packageNames " +
                    "do not include '$expectedAppId' (contract §9, G37).",
            )
        }

        siblingConfigPaths.get().forEach { (otherVariant, relPath) ->
            val otherFile = File(projectRootDir.get(), relPath)
            if (otherVariant != variant && otherFile.exists()) {
                val (otherProjectId, _) = parseGoogleServices(otherFile)
                if (otherProjectId == projectId) {
                    throw GradleException(
                        "Variants '$variant' and '$otherVariant' share Firebase project_id '$projectId'. " +
                            "Each environment must use a separate Firebase project (G37).",
                    )
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseGoogleServices(file: File): Pair<String, Set<String>> {
        val root = try {
            JsonSlurper().parse(file) as? Map<String, Any?>
        } catch (e: Exception) {
            throw GradleException("Malformed JSON in ${file.path}: ${e.message}", e)
        } ?: throw GradleException("Empty or non-object JSON in ${file.path}")

        val projectInfo = root["project_info"] as? Map<String, Any?>
            ?: throw GradleException("Missing 'project_info' in ${file.path}")
        val projectId = (projectInfo["project_id"] as? String)?.trim().orEmpty()
        if (projectId.isEmpty()) {
            throw GradleException("Missing 'project_info.project_id' in ${file.path}")
        }

        val clients = root["client"] as? List<Map<String, Any?>>
            ?: throw GradleException("Missing 'client' array in ${file.path}")
        val packages = clients.mapNotNull { client ->
            val clientInfo = client["client_info"] as? Map<String, Any?>
            val androidInfo = clientInfo?.get("android_client_info") as? Map<String, Any?>
            (androidInfo?.get("package_name") as? String)?.trim()
        }.filter { it.isNotEmpty() }.toSet()

        if (packages.isEmpty()) {
            throw GradleException("No Android client package_name entries in ${file.path}")
        }
        return projectId to packages
    }
}

val stagingExpectedProjectId = providers.gradleProperty("smoothMovesStagingProjectId")
    .orElse(providers.environmentVariable("SMOOTH_MOVES_STAGING_PROJECT_ID"))
    .orElse("smooth-moves-staging")

val releaseExpectedProjectId = providers.gradleProperty("smoothMovesReleaseProjectId")
    .orElse(providers.environmentVariable("SMOOTH_MOVES_RELEASE_PROJECT_ID"))

val requireAllFirebaseConfigs = providers.gradleProperty("requireFirebaseConfig")
    .map { it.equals("true", ignoreCase = true) }
    .orElse(false)

val siblingConfigs = mapOf(
    "debug" to "src/debug/google-services.json",
    "staging" to "src/staging/google-services.json",
    "release" to "src/release/google-services.json",
)

fun registerFirebaseCheck(
    taskName: String,
    variant: String,
    appId: String,
    expectedProj: Provider<String>?,
    forbiddenIds: Set<String>,
    forbidDemo: Boolean,
    alwaysRequireFile: Boolean,
) = tasks.register<VerifyVariantFirebaseConfigTask>(taskName) {
    group = "verification"
    description = "Verifies src/$variant/google-services.json matches $variant environment (G37)."
    variantName.set(variant)
    expectedApplicationId.set(appId)
    if (expectedProj != null) {
        expectedProjectId.set(expectedProj)
    }
    forbiddenProjectIds.set(forbiddenIds)
    forbidDemoPrefix.set(forbidDemo)
    requireFilePresent.set(if (alwaysRequireFile) providers.provider { true } else requireAllFirebaseConfigs)
    val cfg = layout.projectDirectory.file("src/$variant/google-services.json")
    if (cfg.asFile.exists()) {
        configFile.set(cfg)
    }
    val sharedCfg = layout.projectDirectory.file("src/main/google-services.json")
    if (sharedCfg.asFile.exists()) {
        forbiddenSharedConfigFile.set(sharedCfg)
    }
    siblingConfigPaths.set(siblingConfigs)
    projectRootDir.set(layout.projectDirectory.asFile)
}

val verifyDebugFirebaseConfig = registerFirebaseCheck(
    taskName = "verifyDebugFirebaseConfig",
    variant = "debug",
    appId = "$baseAppId.debug",
    expectedProj = providers.provider { "demo-smoothmoves" },
    forbiddenIds = setOf("smooth-moves-staging"),
    forbidDemo = false,
    alwaysRequireFile = true,
)

val verifyStagingFirebaseConfig = registerFirebaseCheck(
    taskName = "verifyStagingFirebaseConfig",
    variant = "staging",
    appId = "$baseAppId.staging",
    expectedProj = stagingExpectedProjectId,
    forbiddenIds = setOf("demo-smoothmoves"),
    forbidDemo = true,
    alwaysRequireFile = false,
)

val verifyReleaseFirebaseConfig = registerFirebaseCheck(
    taskName = "verifyReleaseFirebaseConfig",
    variant = "release",
    appId = baseAppId,
    expectedProj = releaseExpectedProjectId,
    forbiddenIds = setOf("demo-smoothmoves", "smooth-moves-staging"),
    forbidDemo = true,
    alwaysRequireFile = false,
)

val verifyFirebaseConfig = tasks.register("verifyFirebaseConfig") {
    group = "verification"
    description = "Verifies Firebase configuration isolation across debug, staging, and release variants."
    dependsOn(verifyDebugFirebaseConfig, verifyStagingFirebaseConfig, verifyReleaseFirebaseConfig)
}

tasks.matching { it.name == "preDebugBuild" }.configureEach { dependsOn(verifyDebugFirebaseConfig) }
tasks.matching { it.name == "preStagingBuild" }.configureEach { dependsOn(verifyStagingFirebaseConfig) }
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyReleaseFirebaseConfig) }
tasks.matching { it.name == "check" }.configureEach { dependsOn(verifyFirebaseConfig) }

tasks.matching { it.name == "processStagingGoogleServices" }.configureEach {
    enabled = layout.projectDirectory.file("src/staging/google-services.json").asFile.exists()
}
tasks.matching { it.name == "processReleaseGoogleServices" }.configureEach {
    enabled = layout.projectDirectory.file("src/release/google-services.json").asFile.exists()
}
