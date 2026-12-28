import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

plugins {
    `java-library`
    `maven-publish`
//    id("com.github.hierynomus.license") version "0.16.1"
    id("com.gradleup.shadow") version "9.3.1"
    id("me.champeau.jmh") version "0.7.4"
}

group = "me.clip"
version = "2.12.4-DEV-${providers.systemProperty("BUILD_NUMBER").orNull}"

description = "An awesome placeholder provider!"

val paper = sourceSets.create("paper") {
    java.srcDir("src/paper/java")
    java.srcDir("src/nativeComponent/java")

    // paper can see main code
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    runtimeClasspath += output + compileClasspath
}

sourceSets.test {
    compileClasspath += paper.output + paper.compileClasspath
    runtimeClasspath += paper.output + paper.runtimeClasspath
}

repositories {
    maven("https://oss.sonatype.org/content/repositories/snapshots/")

    mavenCentral()

    maven("https://repo.codemc.org/repository/maven-public/")
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    implementation(project(":core"))
    implementation("org.bstats:bstats-bukkit:3.1.0")
    implementation("net.kyori:adventure-platform-bukkit:4.4.1")

    add(paper.compileOnlyConfigurationName, "net.kyori:adventure-platform-bukkit:4.4.1")
    add(paper.compileOnlyConfigurationName, "dev.folia:folia-api:1.21.11-R0.1-SNAPSHOT")

    compileOnly("dev.folia:folia-api:1.21.11-R0.1-SNAPSHOT")
    compileOnlyApi("org.jetbrains:annotations:23.0.0")

    jmh("org.openjdk.jmh:jmh-core:1.37")
    jmh("org.openjdk.jmh:jmh-generator-annprocess:1.37")
    jmhAnnotationProcessor("org.openjdk.jmh:jmh-generator-annprocess:1.37")

    testImplementation("org.junit.jupiter:junit-jupiter:6.0.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8

    withJavadocJar()
    withSourcesJar()

    disableAutoTargetJvm()
}

val buildVersion = version.toString()

tasks {
    named<ProcessResources>("processResources") {
        inputs.property("version", buildVersion)
        expand("version" to buildVersion)
    }

    named("build") {
        dependsOn(named("paperShadowJar"))
    }

    val compilePaper = named<JavaCompile>(paper.compileJavaTaskName)

    val plainJar = register<Jar>("plainJar") {
        dependsOn(compilePaper)
        dependsOn(":core:jar")

        archiveClassifier.set("plain")
        from(sourceSets.main.get().output)
        from(paper.output)
        from(project(":core").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    }

    val combinedSourcesJar = register<Jar>("combinedSourcesJar") {
        destinationDirectory.set(layout.buildDirectory.dir("publication-artifacts"))
        archiveClassifier.set("sources")
        from(sourceSets.main.get().allSource)
        from(paper.allSource)
        from(project(":core").file("src/main/java"))

        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }

    val combinedJavadoc = register<Javadoc>("combinedJavadoc") {
        isFailOnError = false

        source = sourceSets.main.get().allJava + paper.allJava
        classpath = sourceSets.main.get().compileClasspath + paper.compileClasspath

        with(options as StandardJavadocDocletOptions) {
            addStringOption("Xdoclint:none", "-quiet")
            addStringOption("encoding", "UTF-8")
            addStringOption("charSet", "UTF-8")
        }
    }

    val combinedJavadocJar = register<Jar>("combinedJavadocJar") {
        destinationDirectory.set(layout.buildDirectory.dir("publication-artifacts"))
        archiveClassifier.set("javadoc")
        dependsOn(combinedJavadoc)
        from(combinedJavadoc.map { it.destinationDirectory })
    }

    named<Jar>("jar") {
        enabled = false
    }

    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release = 8
    }

    named<JavaCompile>("compileTestJava") {
        dependsOn(compilePaper)
    }

    withType<ShadowJar>().configureEach {
        from(sourceSets.main.get().output)

        archiveClassifier.set("shaded")
        destinationDirectory.set(layout.buildDirectory.dir("intermediates/shadow"))

        relocate("org.bstats", "me.clip.placeholderapi.metrics")
        relocate("net.kyori", "me.clip.placeholderapi.libs.kyori")

        exclude("META-INF/versions/**")

        dependsOn(compilePaper)
    }

    val shadowJar = named<ShadowJar>("shadowJar")
    val paperShadowJar = register<Jar>("paperShadowJar") {
        archiveBaseName.set("PlaceholderAPI")
        archiveVersion.set(buildVersion)
        archiveClassifier.set("")
        manifest.attributes["Multi-Release"] = "true"
        from(shadowJar.map { zipTree(it.archiveFile) })
        from(paper.output)
        dependsOn(shadowJar, compilePaper)
    }
    shadowJar.configure {
        finalizedBy(paperShadowJar)
    }

    named<Test>("test") {
        useJUnitPlatform()
    }

    publishing {
        publications {
            create<MavenPublication>("maven") {
                artifactId = "placeholderapi"

                artifact(plainJar) {
                    builtBy(plainJar)
                    classifier = ""
                }

                artifact(combinedSourcesJar) {
                    builtBy(combinedSourcesJar)
                }

                artifact(combinedJavadocJar) {
                    builtBy(combinedJavadocJar)
                }
            }
        }

        repositories {
            maven {
                if ("-DEV" in version.toString()) {
                    url = uri("https://repo.extendedclip.com/snapshots")
                } else {
                    url = uri("https://repo.extendedclip.com/releases")
                }

                credentials {
                    username = System.getenv("JENKINS_USER")
                    password = System.getenv("JENKINS_PASS")
                }
            }
        }
    }

    named("publish") {
        dependsOn(named("build"))
    }
}

configurations {
    testImplementation {
        extendsFrom(compileOnly.get())
    }
}
