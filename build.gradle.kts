plugins {
    kotlin("jvm") version libs.versions.kotlin.get()
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly(libs.paper.api)
    // Paper 26.2 ships Netty 4.2.15. Compile only; do not shade it into the plugin.
    compileOnly("io.netty:netty-transport:4.2.15.Final")
    implementation(libs.kotlin.stdlib)
}

kotlin {
    jvmToolchain(25)
}

tasks {
    // Keep the default jar from clobbering the shaded artifact (same filename).
    jar {
        archiveClassifier.set("unshaded")
        enabled = false
    }

    shadowJar {
        archiveClassifier.set("")
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        relocate("kotlin", "kcl.hitw.libs.kotlin")
        mergeServiceFiles()
    }

    build {
        dependsOn(shadowJar)
    }

    runServer {
        minecraftVersion(libs.versions.minecraft.get())
        // JLine on a Windows Gradle console corrupts the shared console and the
        // daemon JVM exits with no Java stack. A plain console stays up.
        jvmArgs("-Xms2G", "-Xmx2G", "-Dterminal.jline=false", "-Dterminal.ansi=false")
        // Only the shaded jar. A copy in run/plugins plus pluginJars.from made Paper
        // load two Hitw jars ("Ambiguous plugin name") and overwrites while running
        // then ClassNotFound Opening/ShapeBlocks.
        pluginJars.setFrom(shadowJar)
        doFirst {
            val dir = file("run/plugins")
            if (dir.isDirectory) {
                dir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".jar", true) && it.name.startsWith("hitw", true) }
                    ?.forEach { it.delete() }
            }
        }
    }

    processResources {
        inputs.property("version", version)
        val props = mapOf("version" to version)
        filesMatching("plugin.yml") {
            expand(props)
        }
    }
}
