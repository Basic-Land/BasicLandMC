import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.process.CommandLineArgumentProvider

abstract class SshPublishArguments : CommandLineArgumentProvider {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val archive: RegularFileProperty

    @get:Input
    abstract val destination: Property<String>

    @get:Input
    abstract val minecraftVersion: Property<String>

    override fun asArguments(): Iterable<String> {
        val remoteDirectory = destination.orNull?.takeIf { it.isNotBlank() }
            ?: throw GradleException("Set SSH_PUBLISH_DESTINATION to an scp directory such as user@host:/path/")
        val target = "${remoteDirectory.trimEnd('/')}/server-${minecraftVersion.get()}.jar"
        return listOf(archive.get().asFile.absolutePath, target)
    }
}

plugins {
    java
    id("io.papermc.paperweight.patcher") version "2.0.0-beta.24"
}

val paperMavenPublicUrl = "https://repo.papermc.io/repository/maven-public/"

paperweight {
    upstreams.register("divinemc") {
        applyUpstreamNested = true
        repo = github("BX-Team", "DivineMC")
        ref = providers.gradleProperty("divineRef")

        patchFile {
            path = "divinemc-server/build.gradle.kts"
            outputFile = file("basiclandmc-server/build.gradle.kts")
            patchFile = file("basiclandmc-server/build.gradle.kts.patch")
        }
        patchFile {
            path = "divinemc-api/build.gradle.kts"
            outputFile = file("basiclandmc-api/build.gradle.kts")
            patchFile = file("basiclandmc-api/build.gradle.kts.patch")
        }
        patchRepo("paperApi") {
            upstreamPath = "paper-api"
            patchesDir = file("basiclandmc-api/paper-patches")
            outputDir = file("paper-api")
        }
        patchRepo("purpurApi") {
            upstreamPath = "purpur-api"
            patchesDir = file("basiclandmc-api/purpur-patches")
            outputDir = file("purpur-api")
        }
        patchDir("divinemcApi") {
            upstreamPath = "divinemc-api"
            excludes = listOf("build.gradle.kts", "build.gradle.kts.patch", "paper-patches")
            patchesDir = file("basiclandmc-api/divinemc-patches")
            outputDir = file("divinemc-api")
        }
    }
}

allprojects {
    apply(plugin = "java")
    apply(plugin = "maven-publish")

    java {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }

    tasks.compileJava {
        options.compilerArgs.add("-Xlint:-deprecation")
        options.isWarnings = false
    }

    tasks.withType(JavaCompile::class.java).configureEach {
        options.isFork = true
        options.forkOptions.memoryMaximumSize = "4G"
    }
}

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "maven-publish")

    extensions.configure<JavaPluginExtension> {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }

    tasks.withType<JavaCompile> {
        options.encoding = Charsets.UTF_8.name()
        options.release = 25
        options.isFork = true
    }
    tasks.withType<Javadoc> {
        options.encoding = Charsets.UTF_8.name()
    }
    tasks.withType<ProcessResources> {
        filteringCharset = Charsets.UTF_8.name()
    }
    tasks.withType<Test> {
        testLogging {
            showStackTraces = true
            exceptionFormat = TestExceptionFormat.FULL
            events(TestLogEvent.STANDARD_OUT)
        }
    }

    repositories {
        mavenCentral()
        maven(paperMavenPublicUrl)
        maven("https://jitpack.io")
        maven("https://s01.oss.sonatype.org/content/repositories/snapshots")
    }

    extensions.configure<PublishingExtension> {
        publications.withType<MavenPublication>().configureEach {
            version = "${rootProject.providers.gradleProperty("mcVersion").get().trim()}-SNAPSHOT"
        }

        repositories {
            maven("http://nexus.basicland.cz:8081/repository/dev-snapshots/") {
                name = "BasicLandMCSnapshots"
                isAllowInsecureProtocol = true
                credentials(PasswordCredentials::class)
            }
            maven("http://192.168.1.103:30451/repository/dev-snapshots/") {
                name = "local"
                isAllowInsecureProtocol = true
                credentials {
                    username = "${System.getenv("NEXUS_USERNAME")}"
                    password = "${System.getenv("NEXUS_PASSWORD")}"
                }
            }
        }
    }
}

tasks.register("printMinecraftVersion") {
    doLast {
        println(providers.gradleProperty("mcVersion").get().trim())
    }
}

val sshPublishDestination = providers.environmentVariable("SSH_PUBLISH_DESTINATION")
val sshPublishArguments = objects.newInstance<SshPublishArguments>().apply {
    destination.set(sshPublishDestination)
    minecraftVersion.set(providers.gradleProperty("mcVersion").map { it.trim() })
}

val publishToSsh = tasks.register<Exec>("publishToSsh") {
    group = "publishing"
    description = "Uploads the Paperclip server jar as server-<mcVersion>.jar to SSH_PUBLISH_DESTINATION using the configured SSH credentials."
    executable = "scp"
    dependsOn(":basiclandmc-server:createPaperclipJar")
    argumentProviders.add(sshPublishArguments)
}

project(":basiclandmc-server").tasks.configureEach {
    if (name == "createPaperclipJar") {
        val paperclipTask = this
        val paperclipJar = (this as io.papermc.paperweight.tasks.CreatePaperclipJar).outputZip

        publishToSsh.configure {
            dependsOn(paperclipTask)
            sshPublishArguments.archive.set(paperclipJar)
        }
    }
}
