package echo.music.echoui

import java.net.URI
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** The outcome of reading a theme: what loaded, plus every problem found. */
class ThemeLoadResult(
  val manifest: Manifest?,
  val tokens: Map<ThemeMode, ThemeTokens>,
  val assets: List<AssetRef>,
  val issues: List<Issue>,
) {
  val errors
    get() = issues.filter { it.severity == Severity.ERROR }

  val warnings
    get() = issues.filter { it.severity == Severity.WARNING }

  val ok
    get() = errors.isEmpty() && manifest != null
}

/** Entry point for reading and checking themes. The app's importer and the CLI both use this, so they agree. */
object EchoUi {
  const val MANIFEST = "manifest.json"

  /** Folders this version understands. Others produce a warning. */
  private val knownTopLevel = setOf("manifest.json", "tokens", "assets", "preview", "layouts", "components", "actions.json")

  /** Phase 2 content: accepted but not read yet. */
  private val laterPhase = setOf("layouts", "components", "actions.json")

  private val json = Json { isLenient = false }

  /**
   * Reads and validates a theme.
   *
   * @param appVersion the running app's version name; when given, a newer minAppVersion is reported
   *   as a warning (the theme still loads, and parts the app doesn't understand fall back to defaults)
   */
  fun load(source: ThemeSource, appVersion: String? = null): ThemeLoadResult {
    val d = Diagnostics()
    val files = source.list()

    files.map { it.substringBefore('/') }.toSet().forEach { top ->
      when {
        top !in knownTopLevel -> d.warn(top, "", "Not part of the theme format, ignored")
        top in laterPhase -> d.warn(top, "", "Layouts, components and actions aren't supported by this version yet, ignored")
      }
    }

    val manifestObj = readObject(source, MANIFEST, d)
    if (manifestObj == null) {
      if (!source.exists(MANIFEST)) d.error(MANIFEST, "", "Missing; every theme needs a manifest.json at its root")
      return ThemeLoadResult(null, emptyMap(), emptyList(), d.issues)
    }
    val manifest = ManifestReader.read(manifestObj, d)

    if (manifest != null && appVersion != null) {
      val need = AppVersion.parse(manifest.minAppVersion)
      val have = AppVersion.parse(appVersion)
      if (need != null && have != null && have < need)
        d.warn(MANIFEST, "minAppVersion", "Made for EchoMusic ${manifest.minAppVersion} or newer; some parts may use the built-in look")
    }

    manifest?.preview?.filterNot { source.exists(it) }?.forEach { d.error(MANIFEST, "preview", "Missing file $it") }

    val base = if (source.exists("tokens/base.json")) readObject(source, "tokens/base.json", d) else JsonObject(emptyMap())
    val tokens = linkedMapOf<ThemeMode, ThemeTokens>()
    val assets = mutableListOf<AssetRef>()
    for (mode in manifest?.modes ?: emptyList()) {
      val path = "tokens/${mode.key}.json"
      if (!source.exists(path)) {
        d.error(path, "", "Missing; the manifest declares the ${mode.key} mode")
        continue
      }
      val over = readObject(source, path, d) ?: continue
      val reader = TokenReader(TokenTree.merge(base ?: JsonObject(emptyMap()), over), path, d, modeOnly = over)
      tokens[mode] = reader.read()
      reader.assets.filter { a -> assets.none { it.ref == a.ref } }.forEach { assets += it }
    }

    if (manifest != null) checkAssets(source, manifest, assets, d)

    // Problems in tokens/base.json are found once per mode; report each once.
    return ThemeLoadResult(manifest, tokens, assets, d.issues.distinct())
  }

  private fun checkAssets(source: ThemeSource, manifest: Manifest, assets: List<AssetRef>, d: Diagnostics) {
    for (a in assets) {
      if (!a.isRemote) {
        if (!source.exists(a.ref)) d.error(a.usedAt.substringBefore(' '), a.usedAt.substringAfter(' '), "Missing file ${a.ref}")
        continue
      }
      val uri = runCatching { URI(a.ref) }.getOrNull()
      val where = a.usedAt.substringBefore(' ')
      val path = a.usedAt.substringAfter(' ')
      when {
        uri == null || uri.host == null -> d.error(where, path, "Invalid URL ${a.ref}")
        uri.scheme != "https" -> d.error(where, path, "Remote assets must use https: ${a.ref}")
        Capabilities.LISTENING_DATA in manifest.capabilities -> d.error(where, path, "A theme with listening-data can't load remote assets")
        uri.host.lowercase() !in manifest.remoteDomains -> d.error(where, path, "Host ${uri.host} isn't listed in manifest remoteDomains")
      }
    }
    val used = assets.filter { it.isRemote }.mapNotNull { runCatching { URI(it.ref).host?.lowercase() }.getOrNull() }.toSet()
    manifest.remoteDomains.filterNot { it in used }.forEach { d.warn(MANIFEST, "remoteDomains", "$it is declared but never used") }
  }

  private fun readObject(source: ThemeSource, path: String, d: Diagnostics): JsonObject? {
    if (!source.exists(path)) return null
    val text =
      try {
        source.read(path).decodeToString()
      } catch (e: Exception) {
        d.error(path, "", "Can't read file: ${e.message?.lineSequence()?.firstOrNull()}")
        return null
      }
    val el =
      try {
        json.parseToJsonElement(text)
      } catch (e: Exception) {
        d.error(path, "", "Not valid JSON: ${e.message?.lineSequence()?.firstOrNull()}")
        return null
      }
    return el as? JsonObject ?: run {
      d.error(path, "", "Must contain a JSON object")
      null
    }
  }
}
