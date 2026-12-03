import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure-Kotlin detection engine + shared API models. No Android dependencies, so it is
// reused unchanged by the Android app and by the AI call-assistant server.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(libs.kotlinx.serialization.json)
    // ONNX Runtime API for the optional message model. compileOnly: the Android app supplies
    // the Android build of the same classes; tests use the desktop build.
    compileOnly(libs.onnxruntime.jvm)
    testImplementation(libs.junit)
    testImplementation(libs.onnxruntime.jvm)
}

// Optional: `-PrealSms=<dir>` runs RealSmsEvaluation on a local copy of a real-SMS corpus
// (not stored in this repository; see docs/evaluation).
tasks.test {
    systemProperty("realSms", (findProperty("realSms") ?: "").toString())
    systemProperty("realSmsOut", (findProperty("realSmsOut") ?: "").toString())
    // `-PaiModel=<dir>` with model.int8.onnx + vocab.tsv: tokenizer parity and model evaluation.
    systemProperty("aiModel", (findProperty("aiModel") ?: "").toString())
}
