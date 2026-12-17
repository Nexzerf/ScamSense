import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Public message checker for the website (ontummai.pncs.space/check/).
// Runs the app's own detection engine (:core, unchanged) with the same AI message model
// (message-ai-v7), so a pasted SMS gets the same verdict as in the app with AI turned on.
plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

application {
    mainClass.set("com.scamsense.checkapi.MainKt")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.onnxruntime.jvm) // :core only compiles against it
    // Public Suffix List (inside Guava's InternetDomainName) for the registrable domain, incl. private suffixes.
    implementation("com.google.guava:guava:33.4.8-jre")
    testImplementation(libs.junit)
}

/** Single runnable jar: java -jar check-api/build/libs/check-api.jar */
tasks.register<Jar>("fatJar") {
    group = "build"
    archiveFileName.set("check-api.jar")
    manifest { attributes["Main-Class"] = "com.scamsense.checkapi.MainKt" }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") }.map { zipTree(it) } })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/INDEX.LIST")
}
