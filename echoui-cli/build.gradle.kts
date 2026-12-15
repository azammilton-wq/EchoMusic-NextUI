plugins {
  id("org.jetbrains.kotlin.jvm")
  application
}

kotlin { jvmToolchain(21) }

application {
  mainClass.set("echo.music.echoui.cli.MainKt")
  applicationName = "echoui"
}

dependencies {
  implementation(project(":echoui-schema"))
  implementation("org.snakeyaml:snakeyaml-engine:3.2")
  testImplementation(libs.junit)
}

// A single runnable jar: java -jar echoui-cli/build/libs/echoui.jar
val fatJar by
  tasks.registering(Jar::class) {
    group = "build"
    description = "Builds build/libs/echoui.jar with every dependency inside."
    archiveFileName.set("echoui.jar")
    destinationDirectory.set(layout.buildDirectory.dir("libs"))
    manifest { attributes("Main-Class" to "echo.music.echoui.cli.MainKt") }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from(
      {
        configurations.runtimeClasspath
          .get()
          .filter { it.name.endsWith(".jar") }
          .map { zipTree(it) }
      },
    ) {
      exclude(
        "META-INF/*.SF",
        "META-INF/*.DSA",
        "META-INF/*.RSA",
        "META-INF/*.EC",
        "META-INF/versions/9/module-info.class",
        "module-info.class",
      )
    }
  }
