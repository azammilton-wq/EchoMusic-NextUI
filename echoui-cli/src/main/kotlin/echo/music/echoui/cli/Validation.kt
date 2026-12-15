package echo.music.echoui.cli

import echo.music.echoui.ArchiveException
import echo.music.echoui.DirectorySource
import echo.music.echoui.EchoUi
import echo.music.echoui.EchoUiArchive
import echo.music.echoui.Issue
import echo.music.echoui.Manifest
import echo.music.echoui.Severity
import java.io.File
import java.io.PrintStream
import java.nio.file.Files
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Everything `validate` found, with issues in a stable order: grouped by file, errors first. */
class Report(val manifest: Manifest?, issues: List<Issue>) {
  val issues: List<Issue> =
    issues
      .withIndex()
      .sortedWith(
        compareBy<IndexedValue<Issue>>(
          { fileRank(it.value.file) },
          { it.value.file },
          { it.value.severity.ordinal },
          { it.index },
        ),
      )
      .map { it.value }
      .distinct()

  val errors
    get() = issues.filter { it.severity == Severity.ERROR }

  val warnings
    get() = issues.filter { it.severity == Severity.WARNING }

  val ok
    get() = errors.isEmpty() && manifest != null

  fun printText(out: PrintStream) {
    var file: String? = null
    for (issue in issues) {
      if (issue.file != file) {
        file = issue.file
        out.println(file.ifEmpty { "(theme)" })
      }
      val label = if (issue.severity == Severity.ERROR) "error  " else "warning"
      val where = if (issue.path.isEmpty()) "" else "${issue.path}: "
      out.println("  $label $where${issue.message}")
    }
    if (issues.isNotEmpty()) out.println()
    val counts = "${plural(errors.size, "error")}, ${plural(warnings.size, "warning")}"
    val m = manifest
    when {
      ok && m != null -> out.println("Valid: ${m.name} (${m.id} ${m.version}), $counts")
      else -> out.println("Invalid: $counts")
    }
  }

  fun toJson(): JsonObject = buildJsonObject {
    put("ok", ok)
    val m = manifest
    put(
      "manifest",
      if (m == null) JsonNull
      else
        buildJsonObject {
          put("id", m.id)
          put("name", m.name)
          put("version", m.version)
        },
    )
    put("errors", buildJsonArray { errors.forEach { add(issueJson(it)) } })
    put("warnings", buildJsonArray { warnings.forEach { add(issueJson(it)) } })
  }

  fun printJson(out: PrintStream) {
    out.println(jsonFormat.encodeToString(JsonElement.serializer(), toJson()))
  }

  private fun issueJson(i: Issue) = buildJsonObject {
    put("file", i.file)
    put("path", i.path)
    put("message", i.message)
  }

  private companion object {
    @OptIn(ExperimentalSerializationApi::class)
    val jsonFormat = Json {
      prettyPrint = true
      prettyPrintIndent = "  "
    }

    fun fileRank(file: String) =
      when {
        file == EchoUi.MANIFEST -> 0
        file.startsWith("tokens/") -> 1
        else -> 2
      }

    fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"
  }
}

object Validation {
  /** Validates a theme source folder, reading YAML files as JSON. */
  fun directory(dir: File, appVersion: String? = null): Report =
    source(ProjectSource(DirectorySource(dir)), appVersion)

  fun source(source: ProjectSource, appVersion: String? = null): Report {
    val result = EchoUi.load(source, appVersion)
    return Report(result.manifest, source.translate(result.issues))
  }

  /**
   * Validates a packed theme exactly as the app's importer reads it: no YAML conversion, nothing
   * skipped.
   */
  fun archive(file: File, appVersion: String? = null): Report {
    val tmp = Files.createTempDirectory("echoui-validate").toFile()
    try {
      try {
        file.inputStream().buffered().use { EchoUiArchive.extract(it, tmp) }
      } catch (e: ArchiveException) {
        return Report(
          null,
          listOf(Issue(Severity.ERROR, file.name, "", e.message ?: "Can't open the archive")),
        )
      } catch (e: java.util.zip.ZipException) {
        return Report(
          null,
          listOf(Issue(Severity.ERROR, file.name, "", "Not a valid zip archive: ${e.message}")),
        )
      }
      val result = EchoUi.load(DirectorySource(tmp), appVersion)
      return Report(result.manifest, result.issues)
    } finally {
      tmp.deleteRecursively()
    }
  }
}
