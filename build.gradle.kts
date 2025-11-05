// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    // Android Application Plugin (AGP) - MUST include the version
    id("com.android.application") version "8.1.1" apply false 

    // Kotlin Android Plugin - Use a recent version
    id("org.jetbrains.kotlin.android") version "1.8.21" apply false 
}

// Define the global clean task
tasks.register<Delete>("clean") {
    delete(rootProject.buildDir)
}
