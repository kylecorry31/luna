import org.gradle.api.attributes.java.TargetJvmVersion
import org.gradle.api.tasks.compile.JavaCompile
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm") version "2.5.0"
    id("java-library")
    id("maven-publish")
}

val versionName = "2.5.0"

group = "com.kylecorry"
version = versionName

java {
    withSourcesJar()
}

publishing {
    publications {
        create<MavenPublication>("release") {
            artifactId = "luna"
            from(components["java"])

            pom {
                name.set("Luna")
                description.set("A library of useful Kotlin utilities.")
                url.set("https://github.com/kylecorry31/luna")
                licenses {
                    license {
                        name.set("MIT License")
                        url.set("https://opensource.org/licenses/MIT")
                    }
                }
                developers {
                    developer {
                        id.set("kylecorry31")
                        name.set("Kyle Corry")
                        email.set("kylecorry31@gmail.com")
                    }
                }
                scm {
                    connection.set("scm:git:git://github.com/kylecorry31/luna.git")
                    developerConnection.set("scm:git:ssh://github.com:kylecorry31/luna.git")
                    url.set("https://github.com/kylecorry31/luna")
                }
            }
        }
    }
}

repositories {
    mavenCentral()
    maven("https://jitpack.io") {
        content { includeModule("com.github.kylecorry31", "lynx") }
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    testImplementation("com.github.kylecorry31:lynx:7c0a216bd4")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

configurations.named("testCompileClasspath") {
    attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 17)
}

configurations.named("testRuntimeClasspath") {
    attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 17)
}

tasks.test {
    useJUnitPlatform()
    // Let a scheduled build check more inputs in the property tests
    listOf("lynx.seed", "lynx.iterations.multiplier").forEach { name ->
        providers.systemProperty(name).orNull?.let { systemProperty(name, it) }
    }
    // Property failures report the seed and input in the message
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    javaLauncher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

tasks.named<KotlinCompile>("compileTestKotlin") {
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

tasks.named<JavaCompile>("compileTestJava") {
    javaCompiler = javaToolchains.compilerFor {
        languageVersion = JavaLanguageVersion.of(17)
    }
    sourceCompatibility = "17"
    targetCompatibility = "17"
}

kotlin {
    jvmToolchain(11)
}