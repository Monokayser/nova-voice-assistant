plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin { jvmToolchain(21) }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Desktop build of the same speech engine the app ships, for real audio tests.
    testImplementation("com.alphacephei:vosk:0.3.45")
    testImplementation("org.json:json:20250517")
}

tasks.test {
    maxParallelForks = 4
    systemProperty("nova.model", rootProject.file("app/src/main/assets/model-en.zip").path)
    systemProperty("nova.sounds", rootProject.file("app/src/main/res/raw").path)
    systemProperty("nova.audio", rootProject.file("core/src/test/audio").path)
}
