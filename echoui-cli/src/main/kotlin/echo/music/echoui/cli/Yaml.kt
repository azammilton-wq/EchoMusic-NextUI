package echo.music.echoui.cli

import java.math.BigDecimal
import java.math.BigInteger
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.exceptions.MarkedYamlEngineException
import org.snakeyaml.engine.v2.exceptions.YamlEngineException

class YamlException(message: String) : Exception(message)

/** The result of converting one YAML file: the JSON tree plus warnings about suspicious values. */
class YamlResult(val json: JsonElement, val warnings: List<Pair<String, String>>)

/** Converts YAML (1.2 core schema) into the JSON tree the theme reader understands. */
object YamlJson {
  fun isYaml(path: String) = path.endsWith(".yaml") || path.endsWith(".yml")

  /** `tokens/dark.yaml` -> `tokens/dark.json`. */
  fun jsonName(path: String) = path.substringBeforeLast('.') + ".json"

  /** Parses [text]; throws [YamlException] with a one-line message when it isn't valid. */
  fun convert(text: String, label: String = "yaml"): YamlResult {
    val settings = LoadSettings.builder().setLabel(label).setAllowDuplicateKeys(false).build()
    val doc =
      try {
        Load(settings).loadFromString(text)
      } catch (e: MarkedYamlEngineException) {
        val mark = e.problemMark.orElse(null)
        val where = if (mark != null) " (line ${mark.line + 1}, column ${mark.column + 1})" else ""
        throw YamlException(
          "Not valid YAML: ${e.problem ?: e.message?.lineSequence()?.firstOrNull()}$where",
        )
      } catch (e: YamlEngineException) {
        throw YamlException("Not valid YAML: ${e.message?.lineSequence()?.firstOrNull()}")
      }
    if (doc == null) throw YamlException("The file is empty")
    val warnings = mutableListOf<Pair<String, String>>()
    return YamlResult(toJson(doc, "", warnings), warnings)
  }

  private fun toJson(
    v: Any?,
    path: String,
    warnings: MutableList<Pair<String, String>>,
  ): JsonElement =
    when (v) {
      null -> {
        warnings +=
          path to
            "Empty value. In YAML a value starting with # is a comment, so quote colors: \"#FF2D95\""
        JsonNull
      }
      is Map<*, *> ->
        JsonObject(
          v.entries.associate { (k, value) ->
            val key =
              when (k) {
                is String -> k
                is Number,
                is Boolean -> k.toString()
                else -> throw YamlException("Keys must be plain text${at(path)}")
              }
            key to toJson(value, join(path, key), warnings)
          },
        )
      is List<*> -> JsonArray(v.mapIndexed { i, e -> toJson(e, "$path[$i]", warnings) })
      is String -> JsonPrimitive(v)
      is Boolean -> JsonPrimitive(v)
      is Int,
      is Long,
      is BigInteger,
      is BigDecimal -> JsonPrimitive(v as Number)
      is Double ->
        if (v.isFinite()) JsonPrimitive(v)
        else throw YamlException("Numbers must be finite${at(path)}")
      is Float ->
        if (v.isFinite()) JsonPrimitive(v.toDouble())
        else throw YamlException("Numbers must be finite${at(path)}")
      is Number -> JsonPrimitive(v)
      else -> throw YamlException("Unsupported YAML value (${v.javaClass.simpleName})${at(path)}")
    }

  private fun join(path: String, key: String) = if (path.isEmpty()) key else "$path.$key"

  private fun at(path: String) = if (path.isEmpty()) "" else " at $path"
}
