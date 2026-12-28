import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.tasks.SourceSetContainer

plugins {
    `java-library`
    `maven-publish`
    id("com.gradleup.shadow") version "9.3.1"
}

group = "at.helpch"
version = "1.0.9-DEV-${System.getProperty("BUILD_NUMBER", "local")}"
description = "An awesome placeholder provider!"

repositories {
    mavenCentral()
    maven("https://maven.hytale.com/release/")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
    withJavadocJar()
    withSourcesJar()
    disableAutoTargetJvm()
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
}

val hytaleServerApi = "com.hypixel.hytale:Server:0.8.3"
val annotations = "org.jetbrains:annotations:23.0.0"
val hytaleServerVersion = "=0.8.3"
val curseForgeVersion = "1.0.8-CurseForge"
val coreMain = project(":core").extensions.getByType<SourceSetContainer>().getByName("main")
val coreOutput = coreMain.output

sourceSets.main {
    java.setSrcDirs(listOf("src/main/java", "src/full/java"))
    compileClasspath += coreOutput
    runtimeClasspath += coreOutput
}

val curseforge by sourceSets.creating {
    java.setSrcDirs(listOf("src/main/java", "src/curseforge/java"))
    resources.srcDir("src/main/resources")
    compileClasspath += coreOutput
    runtimeClasspath += coreOutput
}

dependencies {
    implementation("org.yaml:snakeyaml:2.5")
    compileOnly(hytaleServerApi)
    compileOnlyApi(annotations)

    add(curseforge.implementationConfigurationName, "org.yaml:snakeyaml:2.5")
    add(curseforge.compileOnlyConfigurationName, hytaleServerApi)
    add(curseforge.compileOnlyConfigurationName, annotations)

    testImplementation("org.junit.jupiter:junit-jupiter:6.0.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().compileClasspath
}

tasks.named<JavaCompile>("compileJava") {
    dependsOn(":core:classes")
}

tasks.named<JavaCompile>(curseforge.compileJavaTaskName) {
    dependsOn(":core:classes")
}

tasks.named<Jar>("jar") {
    from(coreOutput)
}

tasks.named<Jar>("sourcesJar") {
    from(coreMain.allSource)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.named<Javadoc>("javadoc") {
    classpath += coreOutput
    isFailOnError = false
}

tasks.test {
    useJUnitPlatform()
    systemProperty("java.util.logging.manager", "com.hypixel.hytale.logger.backend.HytaleLogManager")
}

tasks.named<ProcessResources>("processResources") {
    inputs.property("version", project.version.toString())
    inputs.property("serverVersion", hytaleServerVersion)
    filesMatching("manifest.json") {
        expand("version" to project.version, "serverVersion" to hytaleServerVersion)
    }
}

tasks.named<ProcessResources>(curseforge.processResourcesTaskName) {
    inputs.property("version", curseForgeVersion)
    inputs.property("serverVersion", hytaleServerVersion)
    filesMatching("manifest.json") {
        expand("version" to curseForgeVersion, "serverVersion" to hytaleServerVersion)
    }
}

tasks.named<ShadowJar>("shadowJar") {
    dependsOn(tasks.named("classes"), ":core:classes")
    archiveBaseName.set("PlaceholderAPI")
    archiveVersion.set(project.version.toString())
    archiveClassifier.set("hytale")
    from(sourceSets.main.get().output)
    from(coreOutput)
    configurations.set(setOf(project.configurations.getByName("runtimeClasspath")))
    relocate("me.clip.placeholderapi.internal.core", "at.helpch.placeholderapi.internal.core")
    relocate("me.clip.placeholderapi.internal.command", "at.helpch.placeholderapi.internal.command")
    relocate("org.yaml.snakeyaml", "at.helpch.placeholderapi.libs.yaml")
    exclude("META-INF/versions/**")
}

val curseforgeJar by tasks.registering(ShadowJar::class) {
    dependsOn(tasks.named(curseforge.classesTaskName), ":core:classes")
    archiveBaseName.set("PlaceholderAPI")
    archiveVersion.set(curseForgeVersion)
    archiveClassifier.set("")
    from(curseforge.output)
    from(coreOutput)
    configurations.set(setOf(project.configurations.getByName(curseforge.runtimeClasspathConfigurationName)))
    relocate("me.clip.placeholderapi.internal.core", "at.helpch.placeholderapi.internal.core")
    relocate("me.clip.placeholderapi.internal.command", "at.helpch.placeholderapi.internal.command")
    relocate("org.yaml.snakeyaml", "at.helpch.placeholderapi.libs.yaml")
    exclude("META-INF/versions/**")
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "placeholderapi-hytale"
            from(components["java"])
        }
    }
}

tasks.assemble {
    dependsOn(curseforgeJar)
}
