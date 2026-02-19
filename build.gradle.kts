plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
}

group = "com.mathrabbit1028"
version = "0.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.1-R0.1-SNAPSHOT")
    // Paper server doesn't ship Kotlin runtime; bundle it into the plugin jar.
    implementation(kotlin("stdlib"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}

kotlin {
    jvmToolchain(21)
}

tasks {
    processResources {
        // plugin.yml version placeholder replacement
        filesMatching("plugin.yml") {
            expand(
                mapOf(
                    "version" to project.version.toString(),
                    "name" to project.name
                )
            )
        }
    }

    // Build a deployable jar that includes Kotlin runtime (and any future impl deps)
    jar {
        archiveClassifier.set("")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE

        // Include runtime classpath dependencies (e.g., Kotlin stdlib) into the plugin jar.
        from(
            configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) }
        )

        // Avoid signature files that can break jar verification
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")

        manifest {
            attributes["Implementation-Title"] = project.name
            attributes["Implementation-Version"] = project.version
        }
    }

    build {
        dependsOn(jar)
    }

    val copyToServer by registering(Copy::class) {
        group = "dev"
        description = "Copy the plugin jar to the local Paper server plugins folder"

        val pluginsDir = layout.projectDirectory.dir("server/plugins")
    from(jar)
        into(pluginsDir)

        doFirst {
            pluginsDir.asFile.mkdirs()
        }
    }

    val devBuild by registering {
        group = "dev"
        description = "Build the plugin jar and deploy it to server/plugins"
        dependsOn("build")
        finalizedBy(copyToServer)
    }

    val devStart by registering(Exec::class) {
        group = "dev"
        description = "Start the local Paper server (server/start.sh)"
        workingDir = file("server")
        commandLine("zsh", "./start.sh")
    }

    val devRestart by registering(Exec::class) {
        group = "dev"
        description = "Restart the local Paper server (server/restart.sh)"
        workingDir = file("server")
        commandLine("zsh", "./restart.sh")
    }

    val devStop by registering(Exec::class) {
        group = "dev"
        description = "Stop the local Paper server (server/stop.sh)"
        workingDir = file("server")
        commandLine("zsh", "./stop.sh")
    }

    val devCycle by registering {
        group = "dev"
        description = "Build+deploy the plugin, then restart the local server"
        dependsOn(devBuild)
        finalizedBy(devRestart)
    }

    test {
        useJUnitPlatform()
    }
}
