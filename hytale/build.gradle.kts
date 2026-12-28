import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

plugins {
    `java-library`
    id("com.gradleup.shadow") version "9.3.1"
}

group = "at.helpch"
version = "1.0.9-DEV"

repositories {
    mavenCentral()
    maven("https://maven.hytale.com/release/")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
}

val hytaleServerApi = "com.hypixel.hytale:Server:0.8.3"
val annotations = "org.jetbrains:annotations:23.0.0"
val hytaleServerVersion = ">=0.8.3"
val fullVersion = "1.0.9-DEV-${System.getProperty("BUILD_NUMBER", "local")}"
val curseForgeVersion = "1.0.8-CurseForge"

val full by sourceSets.creating {
    java.srcDirs("src/main/java", "src/full/java")
    resources.srcDir("src/main/resources")
}

val curseforge by sourceSets.creating {
    java.srcDirs("src/main/java", "src/curseforge/java")
    resources.srcDir("src/main/resources")
}

sourceSets.main {
    java.setSrcDirs(emptyList<String>())
    resources.setSrcDirs(emptyList<String>())
}

dependencies {
    add(full.implementationConfigurationName, project(":core"))
    add(full.implementationConfigurationName, "org.yaml:snakeyaml:2.5")
    add(full.compileOnlyConfigurationName, hytaleServerApi)
    add(full.compileOnlyConfigurationName, annotations)

    add(curseforge.implementationConfigurationName, project(":core"))
    add(curseforge.implementationConfigurationName, "org.yaml:snakeyaml:2.5")
    add(curseforge.compileOnlyConfigurationName, hytaleServerApi)
    add(curseforge.compileOnlyConfigurationName, annotations)

    testImplementation("org.junit.jupiter:junit-jupiter:6.0.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

sourceSets.test {
    compileClasspath += full.output + full.compileClasspath
    runtimeClasspath += full.output + full.runtimeClasspath + full.compileClasspath
}

tasks.named<JavaCompile>(sourceSets.test.get().compileJavaTaskName) {
    dependsOn(full.classesTaskName)
}

tasks.test {
    useJUnitPlatform()
}

tasks.named<ProcessResources>(full.processResourcesTaskName) {
    filesMatching("manifest.json") {
        expand("version" to fullVersion, "serverVersion" to hytaleServerVersion)
    }
}

tasks.named<ProcessResources>(curseforge.processResourcesTaskName) {
    filesMatching("manifest.json") {
        expand("version" to curseForgeVersion, "serverVersion" to hytaleServerVersion)
    }
}

val hytaleJar by tasks.registering(ShadowJar::class) {
    dependsOn(full.classesTaskName)
    archiveBaseName.set("PlaceholderAPI")
    archiveVersion.set(fullVersion)
    archiveClassifier.set("hytale")
    from(full.output)
    configurations.set(setOf(project.configurations.getByName(full.runtimeClasspathConfigurationName)))
    relocate("me.clip.placeholderapi.internal.core", "at.helpch.placeholderapi.internal.core")
    relocate("org.yaml.snakeyaml", "at.helpch.placeholderapi.libs.yaml")
    exclude("META-INF/versions/**")
}

val curseforgeJar by tasks.registering(ShadowJar::class) {
    dependsOn(curseforge.classesTaskName)
    archiveBaseName.set("PlaceholderAPI")
    archiveVersion.set(curseForgeVersion)
    archiveClassifier.set("")
    from(curseforge.output)
    configurations.set(setOf(project.configurations.getByName(curseforge.runtimeClasspathConfigurationName)))
    relocate("me.clip.placeholderapi.internal.core", "at.helpch.placeholderapi.internal.core")
    relocate("org.yaml.snakeyaml", "at.helpch.placeholderapi.libs.yaml")
    exclude("META-INF/versions/**")
}

tasks.assemble {
    dependsOn(hytaleJar, curseforgeJar)
}

tasks.withType<Javadoc>().configureEach {
    isFailOnError = false
}
