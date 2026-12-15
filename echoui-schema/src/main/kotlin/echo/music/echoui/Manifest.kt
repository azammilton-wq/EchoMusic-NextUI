package echo.music.echoui

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** The schema version this library reads and writes. */
const val CURRENT_SCHEMA_VERSION = 1

data class Author(val name: String, val url: String?)

data class Manifest(
  val schemaVersion: Int,
  val id: String,
  val name: String,
  val version: String,
  val description: String?,
  val author: Author,
  val license: String,
  val minAppVersion: String,
  val modes: List<ThemeMode>,
  val defaultMode: ThemeMode,
  val preview: List<String>,
  val remoteDomains: List<String>,
  val capabilities: Set<String>,
)

enum class ThemeMode(val key: String) {
  LIGHT("light"),
  DARK("dark");

  companion object {
    fun of(key: String) = entries.firstOrNull { it.key == key }
  }
}

object Capabilities {
  const val LISTENING_DATA = "listening-data"
  val known = setOf(LISTENING_DATA)
}

enum class Severity {
  ERROR,
  WARNING,
}

data class Issue(val severity: Severity, val file: String, val path: String, val message: String) {
  override fun toString() = "${severity.name.lowercase()}: $file${if (path.isNotEmpty()) " ($path)" else ""}: $message"
}

/** Collects problems while reading a theme. */
class Diagnostics {
  val issues = mutableListOf<Issue>()
  val errors
    get() = issues.filter { it.severity == Severity.ERROR }

  val warnings
    get() = issues.filter { it.severity == Severity.WARNING }

  fun error(file: String, path: String, message: String) {
    issues += Issue(Severity.ERROR, file, path, message)
  }

  fun warn(file: String, path: String, message: String) {
    issues += Issue(Severity.WARNING, file, path, message)
  }
}

internal object ManifestReader {
  private const val FILE = "manifest.json"
  private val ID = Regex("^[a-z0-9_]+(\\.[a-z0-9_]+)+$")
  private val SEMVER = Regex("^\\d+\\.\\d+\\.\\d+([-+][0-9A-Za-z.-]+)?$")
  private val HOST = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")
  private val known =
    setOf(
      "schemaVersion", "id", "name", "version", "description", "author", "license", "minAppVersion",
      "modes", "defaultMode", "preview", "remoteDomains", "capabilities",
    )

  fun read(obj: JsonObject, d: Diagnostics): Manifest? {
    val before = d.errors.size
    obj.keys.filter { it !in known }.forEach { d.warn(FILE, it, "Unknown field, ignored") }

    val schemaVersion = obj.int("schemaVersion", d)
    if (schemaVersion != null && schemaVersion > CURRENT_SCHEMA_VERSION)
      d.error(FILE, "schemaVersion", "This theme needs schema version $schemaVersion; this app reads up to $CURRENT_SCHEMA_VERSION")
    if (schemaVersion != null && schemaVersion < 1) d.error(FILE, "schemaVersion", "Must be 1 or higher")

    val id = obj.string("id", d)
    if (id != null && (id.length !in 3..100 || !ID.matches(id)))
      d.error(FILE, "id", "Must look like dev.example.mytheme (lowercase letters, digits, _ and dots)")

    val name = obj.string("name", d)
    if (name != null && name.length !in 1..40) d.error(FILE, "name", "Must be 1 to 40 characters")

    val version = obj.string("version", d)
    if (version != null && !SEMVER.matches(version)) d.error(FILE, "version", "Must be a semantic version like 1.0.0")

    val description = obj.string("description", d, required = false)
    if (description != null && description.length > 300) d.error(FILE, "description", "Must be at most 300 characters")

    val authorObj = obj["author"] as? JsonObject
    if (authorObj == null) d.error(FILE, "author", "Required object with a name")
    val authorName = authorObj?.string("name", d, path = "author.name")
    if (authorName != null && authorName.length !in 1..60) d.error(FILE, "author.name", "Must be 1 to 60 characters")
    val authorUrl = authorObj?.string("url", d, required = false, path = "author.url")
    if (authorUrl != null && !authorUrl.startsWith("https://")) d.error(FILE, "author.url", "Must be an https URL")

    val license = obj.string("license", d)
    val minAppVersion = obj.string("minAppVersion", d)
    if (minAppVersion != null && AppVersion.parse(minAppVersion) == null)
      d.error(FILE, "minAppVersion", "Must be a version like 1.5.0")

    val modeKeys = obj.stringList("modes", d) ?: emptyList()
    val modes = modeKeys.mapNotNull { k -> ThemeMode.of(k).also { if (it == null) d.error(FILE, "modes", "Unknown mode '$k'; use light or dark") } }
    if (modeKeys.isEmpty()) d.error(FILE, "modes", "Declare at least one of light, dark")
    if (modes.toSet().size != modes.size) d.error(FILE, "modes", "Duplicate mode")

    val defaultKey = obj.string("defaultMode", d, required = false)
    val defaultMode =
      if (defaultKey == null) modes.firstOrNull()
      else ThemeMode.of(defaultKey).also { if (it == null || it !in modes) d.error(FILE, "defaultMode", "Must be one of the declared modes") }

    val preview = obj.stringList("preview", d) ?: emptyList()
    if (preview.size !in 1..8) d.error(FILE, "preview", "List 1 to 8 images inside preview/")
    preview.filterNot { it.startsWith("preview/") }.forEach { d.error(FILE, "preview", "'$it' must be inside preview/") }

    val remoteDomains = obj.stringList("remoteDomains", d, required = false) ?: emptyList()
    remoteDomains.filterNot { HOST.matches(it) }.forEach { d.error(FILE, "remoteDomains", "'$it' is not a host name") }

    val capabilities = (obj.stringList("capabilities", d, required = false) ?: emptyList()).toSet()
    capabilities.filterNot { it in Capabilities.known }.forEach { d.warn(FILE, "capabilities", "Unknown capability '$it', ignored") }
    if (Capabilities.LISTENING_DATA in capabilities && remoteDomains.isNotEmpty())
      d.error(FILE, "capabilities", "A theme with listening-data can't load remote assets; remove remoteDomains or the capability")

    if (d.errors.size > before) return null
    return Manifest(
      schemaVersion = schemaVersion!!,
      id = id!!,
      name = name!!,
      version = version!!,
      description = description,
      author = Author(authorName!!, authorUrl),
      license = license!!,
      minAppVersion = minAppVersion!!,
      modes = modes,
      defaultMode = defaultMode!!,
      preview = preview,
      remoteDomains = remoteDomains,
      capabilities = capabilities.filter { it in Capabilities.known }.toSet(),
    )
  }

  private fun JsonObject.string(key: String, d: Diagnostics, required: Boolean = true, path: String = key): String? {
    val v = this[key]
    if (v == null) {
      if (required) d.error(FILE, path, "Required")
      return null
    }
    val p = v as? JsonPrimitive
    if (p == null || !p.isString) {
      d.error(FILE, path, "Must be a string")
      return null
    }
    return p.content
  }

  private fun JsonObject.int(key: String, d: Diagnostics): Int? {
    val p = this[key] as? JsonPrimitive
    if (p == null || p.isString || p.intOrNull == null) {
      d.error(FILE, key, "Required whole number")
      return null
    }
    return p.intOrNull
  }

  private fun JsonObject.stringList(key: String, d: Diagnostics, required: Boolean = true): List<String>? {
    val v = this[key]
    if (v == null) {
      if (required) d.error(FILE, key, "Required list")
      return null
    }
    val arr = v as? JsonArray
    if (arr == null || arr.any { !(it is JsonPrimitive && it.isString) }) {
      d.error(FILE, key, "Must be a list of strings")
      return null
    }
    return arr.map { (it as JsonPrimitive).content }
  }
}

/** Dotted numeric version, compared part by part. Pre-release suffixes are ignored. */
data class AppVersion(val parts: List<Int>) : Comparable<AppVersion> {
  override fun compareTo(other: AppVersion): Int {
    for (i in 0 until maxOf(parts.size, other.parts.size)) {
      val c = parts.getOrElse(i) { 0 }.compareTo(other.parts.getOrElse(i) { 0 })
      if (c != 0) return c
    }
    return 0
  }

  companion object {
    fun parse(text: String): AppVersion? {
      val core = text.trim().substringBefore('-').substringBefore('+')
      val parts = core.split('.').map { it.toIntOrNull() ?: return null }
      return if (parts.isEmpty()) null else AppVersion(parts)
    }
  }
}

// Small helpers shared with the token reader.
internal fun JsonPrimitive.numberOrNull(): Double? = if (isString) null else doubleOrNull

internal fun JsonPrimitive.boolOrNull(): Boolean? = if (isString) null else booleanOrNull
