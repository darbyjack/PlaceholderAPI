plugins {
    `java-library`
    id("com.gradleup.shadow") version "9.3.1"
}

group = "me.clip"
version = rootProject.version

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    implementation(project(":core"))
    compileOnlyApi("com.velocitypowered:velocity-api:4.4.1")
    testImplementation("com.velocitypowered:velocity-api:4.4.1")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
}

sourceSets.main {
    java.srcDir("../src/nativeComponent/java")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}

tasks.withType<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>().configureEach {
    archiveClassifier.set("")
    configurations = listOf(project.configurations.runtimeClasspath.get())
    manifest.attributes["Implementation-Version"] = project.version
}

tasks.jar {
    archiveClassifier.set("plain")
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    filesMatching("velocity-plugin.json") {
        expand("version" to project.version)
    }
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}
