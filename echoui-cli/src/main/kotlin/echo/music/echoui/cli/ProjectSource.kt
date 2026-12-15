package echo.music.echoui.cli

import echo.music.echoui.Issue
import echo.music.echoui.Severity
import echo.music.echoui.ThemeSource
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * A theme source folder as an author keeps it, seen the way the app will see the packed archive:
 * - `x.yaml` / `x.yml` is served as `x.json`, converted to JSON
 * - hidden files and OS clutter (`.DS_Store`, `Thumbs.db`, `__MACOSX/`) are left out
 *
 * Problems found while doing this are in [issues]. Use [translate] to point the validator's issues
 * back at the files the author actually edits.
 */
class ProjectSource(private val inner: ThemeSource) : ThemeSource {
  private class Entry(val origin: String, val converted: JsonElement?)

  private val entries = linkedMapOf<String, Entry>()
  private val ownIssues = mutableListOf<Issue>()

  /**
   * Served paths whose YAML couldn't be converted; the validator's parse errors for them are
   * replaced.
   */
  private val failed = mutableSetOf<String>()

  init {
    val files = inner.list().filterNot { isJunk(it) }
    val plain = files.filterNot { YamlJson.isYaml(it) }.toSet()
    for (path in files) {
      if (!YamlJson.isYaml(path)) {
        entries[path] = Entry(path, null)
        continue
      }
      val target = YamlJson.jsonName(path)
      val other = entries[target]
      when {
        target in plain -> {
          ownIssues += Issue(Severity.ERROR, path, "", "Both $target and $path exist; keep one")
          continue
        }
        other != null -> {
          ownIssues +=
            Issue(Severity.ERROR, path, "", "Both ${other.origin} and $path exist; keep one")
          continue
        }
      }
      try {
        val result = YamlJson.convert(inner.read(path).decodeToString(), path)
        result.warnings.forEach { (p, m) -> ownIssues += Issue(Severity.WARNING, path, p, m) }
        entries[target] = Entry(path, result.json)
      } catch (e: YamlException) {
        ownIssues += Issue(Severity.ERROR, path, "", e.message ?: "Not valid YAML")
        failed += target
        entries[target] = Entry(path, null)
      }
    }
  }

  /** Problems with the YAML files themselves. */
  val issues: List<Issue>
    get() = ownIssues.toList()

  /** The file an author edits for a served [path] (`tokens/dark.yaml` for `tokens/dark.json`). */
  fun origin(path: String) = entries[path]?.origin ?: path

  /** True if [path] is served from a YAML file. */
  fun isConverted(path: String) = entries[path]?.converted != null

  /**
   * Adds this source's own issues to [validatorIssues] and maps file names back to their origin.
   */
  fun translate(validatorIssues: List<Issue>): List<Issue> =
    ownIssues +
      validatorIssues
        .filterNot {
          it.file in failed && it.path.isEmpty() && it.message.startsWith("Not valid JSON")
        }
        .map { if (entries[it.file]?.origin != it.file) it.copy(file = origin(it.file)) else it }

  override fun exists(path: String) = path in entries

  override fun read(path: String): ByteArray {
    val e = entries[path] ?: throw java.io.FileNotFoundException(path)
    return if (e.converted != null) encode(e.converted).encodeToByteArray()
    else inner.read(e.origin)
  }

  override fun list() = entries.keys.sorted()

  companion object {
    private val junkNames = setOf("Thumbs.db", "ehthumbs.db", "desktop.ini", "__MACOSX")

    @OptIn(ExperimentalSerializationApi::class)
    private val pretty = Json {
      prettyPrint = true
      prettyPrintIndent = "  "
    }

    fun encode(json: JsonElement) = pretty.encodeToString(JsonElement.serializer(), json) + "\n"

    /** Hidden files (any path part starting with '.') and files operating systems leave behind. */
    fun isJunk(path: String) = path.split('/').any { it.startsWith(".") || it in junkNames }
  }
}
