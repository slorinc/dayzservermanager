plugins {
    id("com.gradle.develocity") version "4.6.2"
}

rootProject.name = "Dayz Server Manager"

develocity {
    buildScan {
        tag("engineering-manager")
    }
}
