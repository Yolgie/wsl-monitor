plugins {
    kotlin("jvm") version "2.3.0"
    application
}

group = "at.cnoize"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

application {
    mainClass.set("at.cnoize.wslmonitor.WslMonitorKt")
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.0.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    val installedApp = tasks.installDist.map { it.destinationDir }
    dependsOn(tasks.installDist)
    inputs.dir(installedApp)
    systemProperty("wslMonitor.installDir", installedApp.get().absolutePath)
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(21)
}
