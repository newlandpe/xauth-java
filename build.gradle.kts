plugins {
    alias(libs.plugins.protobuf) apply false
    alias(libs.plugins.shadow) apply false
}

allprojects {
    group = "com.chernegasergiy.xauth"
    version = "2.0.0"
}

subprojects {
    apply(plugin = "java")

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
        maven("https://repo.powernukkitx.org/releases")
        maven("https://repo.opencollab.dev/maven-releases")
        maven("https://repo.opencollab.dev/maven-snapshots")
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        // Paper/Spigot 1.20.x servers commonly run on Java 17, so the shared core and the Bukkit adapter target it.
        options.release = if (project.name == "common" || project.name == "paper") 17 else 21
    }
}
