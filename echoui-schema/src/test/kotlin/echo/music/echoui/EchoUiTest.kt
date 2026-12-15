package echo.music.echoui

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EchoUiTest {
  private val manifest =
    """
    {
      "schemaVersion": 1,
      "id": "dev.test.neon",
      "name": "Neon",
      "version": "1.0.0",
      "author": { "name": "tester" },
      "license": "MIT",
      "minAppVersion": "1.4.0",
      "modes": ["dark"],
      "preview": ["preview/a.png"]
    }
    """

  private val darkTokens =
    """
    {
      "color": {
        "generate": { "seed": "{album.vibrant}", "style": "vibrant" },
        "primary": "#FF2D95",
        "background": "#000000",
        "onPrimary": "onColor({color.primary})",
        "echo": {
          "seekInactive": "alpha({color.primary}, 0.2)",
          "playerBackground": "mix({album.mutedDark}, #000000, 0.5)"
        }
      },
      "font": { "display": { "files": [{ "src": "assets/fonts/x.ttf", "weight": 800 }] }, "body": { "system": "sans-serif" } },
      "type": { "displayLarge": { "font": "display", "size": 57, "weight": "bold" }, "echo.playerTitle": { "font": "display", "size": 28, "transform": "uppercase" } },
      "shape": { "medium": { "corner": 20, "style": "squircle" }, "echo.miniPlayer": { "corner": "50%" }, "echo.artwork": { "corners": [32, 32, 8, 8] } },
      "space": { "md": 16, "lg": "{space.md}" },
      "motion": {
        "duration": { "medium": 300 },
        "easing": { "bouncy": { "spring": { "damping": 0.6, "stiffness": 400 } } },
        "transition": { "screenEnter": { "type": "slide+fade", "from": "end", "duration": "{motion.duration.medium}", "easing": "{motion.easing.bouncy}" } }
      },
      "effect": { "gradient": { "bg": { "type": "linear", "angle": 180, "colors": "{album.gradient}" } } }
    }
    """

  private fun theme(vararg files: Pair<String, String>): File {
    val dir = Files.createTempDirectory("echoui").toFile()
    val all = mapOf("manifest.json" to manifest, "tokens/dark.json" to darkTokens, "preview/a.png" to "png", "assets/fonts/x.ttf" to "ttf") + files
    for ((path, text) in all) {
      if (text.isEmpty()) continue
      File(dir, path).apply { parentFile.mkdirs() }.writeText(text)
    }
    return dir
  }

  private fun load(vararg files: Pair<String, String>) = EchoUi.load(DirectorySource(theme(*files)), appVersion = "1.4.12")

  @Test
  fun validThemeLoads() {
    val r = load()
    assertTrue(r.errors.joinToString("\n"), r.ok)
    val t = r.tokens.getValue(ThemeMode.DARK)
    assertEquals(Expr.Color(0xFFFF2D95.toInt()), t.colors["primary"])
    assertEquals("vibrant", t.generate?.style)
    assertTrue(t.followsAlbum)
    assertEquals(16.0, t.space["lg"])
    assertEquals(700, t.type.getValue("displayLarge").weight)
    assertEquals(CornerSize(50.0, true), t.shapes.getValue("echo.miniPlayer").corners[0])
    assertEquals(300, t.motion.transitions.getValue("screenEnter").durationMs)
    assertTrue(t.motion.transitions.getValue("screenEnter").easing is EasingDef.Spring)
    assertTrue(t.effects.gradient.getValue("bg").albumGradient)
  }

  @Test
  fun colorFunctionsEvaluate() {
    val t = load().tokens.getValue(ThemeMode.DARK)
    val seek = ColorFunctions.evaluate(t.colors.getValue("echo.seekInactive"), null, 0)
    assertEquals(0x33FF2D95, seek)
    assertEquals(0xFF000000.toInt(), ColorFunctions.evaluate(t.colors.getValue("onPrimary"), null, 0))
    val album = mapOf("mutedDark" to 0xFF202020.toInt())
    assertEquals(0xFF101010.toInt(), ColorFunctions.evaluate(t.colors.getValue("echo.playerBackground"), album, 0))
    // Without artwork the fallback is used.
    assertEquals(ColorMath.mix(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0.5), ColorFunctions.evaluate(t.colors.getValue("echo.playerBackground"), null, 0xFFFFFFFF.toInt()))
  }

  @Test
  fun circularReferenceIsAnError() {
    val r = load("tokens/dark.json" to """{ "color": { "primary": "{color.secondary}", "secondary": "{color.primary}" } }""")
    assertFalse(r.ok)
    assertTrue(r.errors.any { "Circular" in it.message })
  }

  @Test
  fun badValuesAreReported() {
    val r = load("tokens/dark.json" to """{ "color": { "primary": "#12345", "secondary": "{color.nope}", "tertiary": "alpha(#FFFFFF)", "background": "{album.shiny}" } }""")
    val msgs = r.errors.joinToString("\n") { it.message }
    assertTrue(msgs, "Invalid color" in msgs)
    assertTrue(msgs, "doesn't point at any token" in msgs)
    assertTrue(msgs, "takes 2 argument" in msgs)
    assertTrue(msgs, "Unknown album color" in msgs)
  }

  @Test
  fun missingModeFileAndAssets() {
    val r = load("manifest.json" to manifest.replace("\"modes\": [\"dark\"]", "\"modes\": [\"dark\", \"light\"]"), "assets/fonts/x.ttf" to "")
    val msgs = r.errors.joinToString("\n") { it.message }
    assertTrue(msgs, "light mode" in msgs)
    assertTrue(msgs, "Missing file assets/fonts/x.ttf" in msgs)
  }

  @Test
  fun remoteAssetsMustBeDeclaredAndHttps() {
    val tokens = """{ "font": { "a": { "files": [{ "src": "https://cdn.example.com/a.ttf" }, { "src": "http://cdn.example.com/b.ttf" }, { "src": "https://evil.example.org/c.ttf" }] } } }"""
    val r = load("tokens/dark.json" to tokens, "manifest.json" to manifest.replace("\"modes\"", "\"remoteDomains\": [\"cdn.example.com\"], \"modes\""))
    val msgs = r.errors.joinToString("\n") { it.message }
    assertTrue(msgs, "must use https" in msgs)
    assertTrue(msgs, "evil.example.org isn't listed" in msgs)
    assertFalse(msgs, "cdn.example.com isn't listed" in msgs)
  }

  @Test
  fun listeningDataBlocksRemoteAssets() {
    val m = manifest.replace("\"modes\"", "\"capabilities\": [\"listening-data\"], \"remoteDomains\": [\"cdn.example.com\"], \"modes\"")
    val r = load("manifest.json" to m)
    assertTrue(r.errors.any { "listening-data" in it.message })
  }

  @Test
  fun newerSchemaIsRejectedAndNewerAppIsAWarning() {
    assertFalse(load("manifest.json" to manifest.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")).ok)
    val r = load("manifest.json" to manifest.replace("1.4.0", "9.0.0"))
    assertTrue(r.ok)
    assertTrue(r.warnings.any { "9.0.0" in it.message })
  }

  @Test
  fun badManifestFields() {
    val m = manifest.replace("dev.test.neon", "Not An Id").replace("1.0.0", "one")
    val msgs = load("manifest.json" to m).errors.joinToString("\n") { it.path }
    assertTrue(msgs, "id" in msgs)
    assertTrue(msgs, "version" in msgs)
  }

  @Test
  fun packAndExtractRoundTrip() {
    val dir = theme()
    val out = File.createTempFile("theme", ".echoui")
    EchoUiArchive.pack(dir, out)
    val dest = Files.createTempDirectory("x").toFile().resolve("t")
    val files = EchoUiArchive.extract(out.inputStream(), dest)
    assertTrue("manifest.json" in files)
    assertTrue(EchoUi.load(DirectorySource(dest)).ok)
  }

  @Test
  fun zipSlipIsRejected() {
    for (bad in listOf("../evil.txt", "/etc/evil", "a/../../evil", "C:/evil", "..\\evil")) {
      val bytes = ByteArrayOutputStream().also { bo -> ZipOutputStream(bo).use { it.putNextEntry(ZipEntry(bad)); it.write(1); it.closeEntry() } }.toByteArray()
      val dest = Files.createTempDirectory("x").toFile().resolve("t")
      try {
        EchoUiArchive.extract(ByteArrayInputStream(bytes), dest)
        fail("Accepted $bad")
      } catch (e: ArchiveException) {
        assertNotNull(e.message)
      }
    }
  }

  @Test
  fun zipBombIsRejected() {
    val bytes =
      ByteArrayOutputStream().also { bo ->
        ZipOutputStream(bo).use { z ->
          z.putNextEntry(ZipEntry("assets/zeros"))
          val chunk = ByteArray(1024 * 1024)
          repeat(200) { z.write(chunk) }
          z.closeEntry()
        }
      }.toByteArray()
    val dest = Files.createTempDirectory("x").toFile().resolve("t")
    try {
      EchoUiArchive.extract(ByteArrayInputStream(bytes), dest)
      fail("Accepted a zip bomb")
    } catch (e: ArchiveException) {
      assertTrue(e.message!!.contains("zip bomb"))
    }
  }

  @Test
  fun parserHandlesNesting() {
    val e = ExprParser.parse("mix( alpha({a.b}, 50%), #000000 , 0.25)")
    assertEquals(Expr.Call("mix", listOf(Expr.Call("alpha", listOf(Expr.Ref("a.b"), Expr.Num(50.0, true))), Expr.Color(0xFF000000.toInt()), Expr.Num(0.25))), e)
  }

  @Test
  fun lookupPrefersDottedKeys() {
    val t = load("tokens/dark.json" to """{ "type": { "echo.playerTitle": { "size": 20 }, "echo.big": { "size": "{type.echo.playerTitle.size}" } } }""").tokens.getValue(ThemeMode.DARK)
    assertEquals(20.0, t.type.getValue("echo.big").size)
  }

  @Test
  fun baseProblemsAreReportedOnceAgainstBase() {
    val m = manifest.replace("\"modes\": [\"dark\"]", "\"modes\": [\"dark\", \"light\"]")
    val r = load("manifest.json" to m, "tokens/base.json" to """{ "color": { "secondary": "{color.nope}" } }""", "tokens/light.json" to "{}")
    val bad = r.errors.filter { "color.nope" in it.message }
    assertEquals(r.errors.toString(), 1, bad.size)
    assertEquals("tokens/base.json", bad[0].file)
  }
}
