package echo.music.echoui.cli

import echo.music.echoui.DirectorySource
import echo.music.echoui.EchoUi
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.nio.file.Files
import java.util.zip.ZipFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliTest {
  private val cwd: File = Files.createTempDirectory("echoui-cli").toFile()

  private class Result(val code: Int, val out: String, val err: String)

  private fun run(vararg args: String): Result {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val code = Cli(PrintStream(out, true), PrintStream(err, true), cwd).run(args.toList())
    return Result(code, out.toString(), err.toString())
  }

  @After
  fun tearDown() {
    cwd.deleteRecursively()
  }

  private fun write(path: String, text: String) {
    val f = File(cwd, path)
    f.parentFile.mkdirs()
    f.writeText(text.trimIndent())
  }

  // ---- init ----

  @Test
  fun initTemplatesValidateWithoutIssues() {
    for (template in Templates.names) {
      val r =
        run(
          "init",
          template,
          "--template",
          template,
          "--id",
          "dev.test.$template",
          "--name",
          "Test $template",
        )
      assertEquals(r.err, 0, r.code)
      val v = run("validate", template)
      assertEquals(v.out, 0, v.code)
      assertTrue(v.out, v.out.contains("0 errors, 0 warnings"))
    }
    assertEquals(listOf("dark"), modes("minimal"))
    assertEquals(listOf("dark", "light"), modes("full"))
    assertTrue(File(cwd, "full/tokens/base.json").isFile)
    assertTrue(File(cwd, "minimal/preview/player.png").length() > 0)
  }

  private fun modes(dir: String) =
    EchoUi.load(DirectorySource(File(cwd, dir))).manifest!!.modes.map { it.key }

  @Test
  fun fullTemplateUsesEverySection() {
    run("init", "full", "--template", "full")
    val t = EchoUi.load(DirectorySource(File(cwd, "full"))).tokens.values.first()
    assertTrue(t.generate != null && t.followsAlbum)
    assertTrue(t.colors.keys.any { it.startsWith("echo.") })
    for (section in
      listOf(t.fonts, t.type, t.shapes, t.space, t.size, t.borders, t.elevation)) assertTrue(
      section.isNotEmpty(),
    )
    assertTrue(t.type.containsKey("echo.playerTitle"))
    assertTrue(
      t.motion.durations.isNotEmpty() &&
        t.motion.easings.isNotEmpty() &&
        t.motion.transitions.isNotEmpty(),
    )
    assertTrue(
      t.effects.glass.isNotEmpty() &&
        t.effects.blur.isNotEmpty() &&
        t.effects.gradient.isNotEmpty(),
    )
  }

  @Test
  fun initDefaultsFromFolderName() {
    assertEquals(0, run("init", "cool-theme").code)
    val m = EchoUi.load(DirectorySource(File(cwd, "cool-theme"))).manifest!!
    assertEquals("dev.example.cool_theme", m.id)
    assertEquals("Cool Theme", m.name)
  }

  @Test
  fun initRefusesNonEmptyFolder() {
    write("taken/notes.txt", "hello")
    val r = run("init", "taken")
    assertEquals(2, r.code)
    assertTrue(r.err.contains("not empty"))
    assertFalse(File(cwd, "taken/manifest.json").exists())
  }

  // ---- usage ----

  @Test
  fun usageErrorsExitWith2() {
    assertEquals(2, run().code)
    assertEquals(2, run("frobnicate").code)
    assertEquals(2, run("validate").code)
    assertEquals(2, run("validate", "a", "b").code)
    assertEquals(2, run("validate", "x", "--nope").code)
    assertEquals(2, run("init", "x", "--template", "huge").code)
    assertEquals(2, run("init", "x", "--id", "Not An Id").code)
    assertEquals(2, run("pack", "x", "-o").code)
    assertEquals(2, run("validate", "missing-folder").code)
    assertEquals(2, run("unpack", "missing.echoui", "out").code)
  }

  @Test
  fun helpAndVersion() {
    val h = run("--help")
    assertEquals(0, h.code)
    assertTrue(h.out.contains("validate"))
    for (c in listOf("init", "validate", "pack", "unpack")) {
      val r = run(c, "--help")
      assertEquals(0, r.code)
      assertTrue(r.out, r.out.startsWith("Usage: echoui $c"))
    }
    val v = run("--version")
    assertEquals(0, v.code)
    assertTrue(v.out.startsWith("echoui ${Cli.VERSION}"))
  }

  // ---- validate ----

  @Test
  fun validationErrorsExitWith1() {
    run("init", "t")
    write("t/tokens/dark.json", """{ "color": { "primary": "{color.missing}" } }""")
    val r = run("validate", "t")
    assertEquals(1, r.code)
    assertTrue(
      r.out,
      r.out.contains("tokens/dark.json\n  error   color.primary: Reference {color.missing}"),
    )
    assertTrue(r.out.contains("Invalid: 1 error"))
  }

  @Test
  fun warningsStillExitWith0() {
    run("init", "t")
    write("t/notes.txt", "not part of a theme")
    val r = run("validate", "t", "--app-version", "1.0.0")
    assertEquals(r.out, 0, r.code)
    assertTrue(r.out.contains("2 warnings"))
  }

  @Test
  fun jsonReportShape() {
    run("init", "t", "--id", "dev.test.json", "--name", "Json")
    val ok = parse(run("validate", "t", "--json"))
    assertEquals(setOf("ok", "manifest", "errors", "warnings"), ok.keys)
    assertEquals(JsonPrimitive(true), ok["ok"])
    val m = ok["manifest"]!!.jsonObject
    assertEquals(setOf("id", "name", "version"), m.keys)
    assertEquals("dev.test.json", m["id"]!!.jsonPrimitive.content)
    assertEquals(JsonArray(emptyList()), ok["errors"])

    write("t/tokens/dark.json", """{ "color": { "primary": 5 }, "colour": {} }""")
    val bad = parse(run("validate", "t", "--json"), expectCode = 1)
    assertEquals(JsonPrimitive(false), bad["ok"])
    val error = (bad["errors"] as JsonArray).single().jsonObject
    assertEquals(setOf("file", "path", "message"), error.keys)
    assertEquals("tokens/dark.json", error["file"]!!.jsonPrimitive.content)
    assertEquals("color.primary", error["path"]!!.jsonPrimitive.content)
    val warning = (bad["warnings"] as JsonArray).single().jsonObject
    assertEquals("colour", warning["path"]!!.jsonPrimitive.content)

    File(cwd, "t/manifest.json").delete()
    val none = parse(run("validate", "t", "--json"), expectCode = 1)
    assertEquals(JsonNull, none["manifest"])
  }

  private fun parse(r: Result, expectCode: Int = 0): JsonObject {
    assertEquals(r.out, expectCode, r.code)
    return Json.parseToJsonElement(r.out).jsonObject
  }

  @Test
  fun validatesArchives() {
    run("init", "t")
    assertEquals(0, run("pack", "t", "-o", "t.echoui").code)
    assertEquals(0, run("validate", "t.echoui").code)

    File(cwd, "junk.echoui").writeText("not a zip")
    val r = run("validate", "junk.echoui")
    assertEquals(1, r.code)
    assertTrue(r.out.contains("junk.echoui"))
  }

  // ---- pack / unpack ----

  @Test
  fun packUnpackRoundTrip() {
    run("init", "src", "--template", "full", "--id", "dev.test.round", "--name", "Round")
    File(cwd, "src/.DS_Store").writeText("x")
    File(cwd, "src/preview/Thumbs.db").writeText("x")
    File(cwd, "src/.git/config").apply { parentFile.mkdirs() }.writeText("x")

    val p = run("pack", "src")
    assertEquals(p.err, 0, p.code)
    val archive = File(cwd, "dev.test.round-1.0.0.echoui")
    assertTrue(archive.isFile)
    val names = ZipFile(archive).use { z -> z.entries().toList().map { it.name } }
    assertEquals(names.sorted(), names)
    assertFalse(
      names.any { it.contains(".DS_Store") || it.contains("Thumbs.db") || it.contains(".git") },
    )

    val u = run("unpack", archive.name, "out")
    assertEquals(u.err, 0, u.code)
    for (path in DirectorySource(File(cwd, "out")).list()) assertArrayEquals(
      path,
      File(cwd, "src/$path").readBytes(),
      File(cwd, "out/$path").readBytes(),
    )
    assertEquals(DirectorySource(File(cwd, "out")).list().size, names.size)

    // Unpacking into a non-empty folder is refused.
    assertEquals(2, run("unpack", archive.name, "out").code)
  }

  @Test
  fun packIsReproducibleAndRespectsForce() {
    run("init", "src")
    assertEquals(0, run("pack", "src", "-o", "a.echoui").code)
    val first = File(cwd, "a.echoui").readBytes()
    File(cwd, "src/manifest.json").setLastModified(1_000_000_000L)
    assertEquals(2, run("pack", "src", "-o", "a.echoui").code)
    assertEquals(0, run("pack", "src", "--output", "a.echoui", "--force").code)
    assertArrayEquals(first, File(cwd, "a.echoui").readBytes())
  }

  @Test
  fun packRefusesInvalidTheme() {
    run("init", "src")
    write("src/tokens/dark.json", """{ "color": { "primary": "red" } }""")
    val r = run("pack", "src", "-o", "a.echoui")
    assertEquals(1, r.code)
    assertFalse(File(cwd, "a.echoui").exists())
  }

  // ---- YAML ----

  private val yamlTokens =
    """
    # Comment
    color:
      primary: "#FF2D95"
      onPrimary: "onColor({color.primary})"
      echo:
        seekInactive: "alpha({color.primary}, 0.2)"
    type:
      echo.playerTitle: { size: 28, weight: bold, transform: uppercase }
    motion:
      easing:
        bouncy:
          spring: { damping: 0.6, stiffness: 400 }
    """

  @Test
  fun yamlIsValidatedAndPackedAsJson() {
    run("init", "src", "--id", "dev.test.yaml")
    File(cwd, "src/tokens/dark.json").delete()
    write("src/tokens/dark.yaml", yamlTokens)
    write(
      "src/manifest.yml",
      File(cwd, "src/manifest.json").readText().let { Json.parseToJsonElement(it).toString() },
    )
    File(cwd, "src/manifest.json").delete()

    val v = run("validate", "src")
    assertEquals(v.out, 0, v.code)

    assertEquals(0, run("pack", "src", "-o", "y.echoui").code)
    val names = ZipFile(File(cwd, "y.echoui")).use { z -> z.entries().toList().map { it.name } }
    assertEquals(listOf("manifest.json", "preview/player.png", "tokens/dark.json"), names)

    assertEquals(0, run("unpack", "y.echoui", "out").code)
    val dark = Json.parseToJsonElement(File(cwd, "out/tokens/dark.json").readText()).jsonObject
    val color = dark["color"]!!.jsonObject
    assertEquals("#FF2D95", color["primary"]!!.jsonPrimitive.content)
    val spring =
      dark["motion"]!!
        .jsonObject["easing"]!!
        .jsonObject["bouncy"]!!
        .jsonObject["spring"]!!
        .jsonObject
    assertEquals(0.6, spring["damping"]!!.jsonPrimitive.content.toDouble(), 0.0)
    assertFalse(spring["damping"]!!.jsonPrimitive.isString)
    assertEquals(0, run("validate", "y.echoui").code)
  }

  @Test
  fun yamlProblemsPointAtTheYamlFile() {
    run("init", "src")
    File(cwd, "src/tokens/dark.json").delete()
    write("src/tokens/dark.yaml", "color:\n  primary: #FF2D95\n  background: \"{color.nope}\"\n")
    val issues = parse(run("validate", "src", "--json"), expectCode = 1)
    val errors = (issues["errors"] as JsonArray).map { it.jsonObject }
    assertTrue(errors.all { it["file"]!!.jsonPrimitive.content == "tokens/dark.yaml" })
    assertTrue(errors.any { it["path"]!!.jsonPrimitive.content == "color.background" })
    val warning = (issues["warnings"] as JsonArray).single().jsonObject
    assertTrue(warning["message"]!!.jsonPrimitive.content.contains("quote"))

    write("src/tokens/dark.yaml", "color: [\n")
    val r = run("validate", "src")
    assertEquals(1, r.code)
    assertTrue(r.out, r.out.contains("tokens/dark.yaml\n  error   Not valid YAML"))
    assertFalse(r.out.contains("Not valid JSON"))
  }

  @Test
  fun jsonAndYamlTogetherIsAnError() {
    run("init", "src")
    write("src/tokens/dark.yml", "color: {}")
    val r = run("validate", "src")
    assertEquals(1, r.code)
    assertTrue(r.out.contains("Both tokens/dark.json and tokens/dark.yml exist"))
  }

  @Test
  fun yamlConversion() {
    val r = YamlJson.convert("a: 1\nb: [true, 'x', 2.5, null]\n\"c.d\": { e: -3 }\n")
    assertEquals(
      Json.parseToJsonElement("""{"a":1,"b":[true,"x",2.5,null],"c.d":{"e":-3}}"""),
      r.json,
    )
    assertEquals(listOf("b[3]"), r.warnings.map { it.first })
    assertTrue(runCatching { YamlJson.convert("a: 1\na: 2\n") }.exceptionOrNull() is YamlException)
    assertTrue(runCatching { YamlJson.convert("") }.exceptionOrNull() is YamlException)
  }

  // ---- shipped example ----

  @Test
  fun neonExampleIsValid() {
    val dir = File("../docs/echoui/examples/neon")
    assertTrue(File(dir, "tokens/dark.yaml").isFile)
    val report = Validation.directory(dir)
    assertTrue(report.issues.joinToString("\n"), report.ok && report.issues.isEmpty())
  }
}
