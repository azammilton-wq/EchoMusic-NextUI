package echo.music.echoui

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Design tokens for one mode, with every reference resolved. Anything absent uses the built-in value. */
data class ThemeTokens(
  val generate: ColorGenerate?,
  /** Material roles by Compose name ("primary"), EchoMusic roles as "echo.<name>". */
  val colors: Map<String, Expr>,
  val fonts: Map<String, FontFamilyDef>,
  val type: Map<String, TypeStyleDef>,
  val shapes: Map<String, ShapeDef>,
  val space: Map<String, Double>,
  val size: Map<String, Double>,
  val elevation: Map<String, Double>,
  val borders: Map<String, BorderDef>,
  val motion: MotionDef,
  val effects: EffectsDef,
) {
  /** True if any color follows the current track. */
  val followsAlbum: Boolean
    get() = generate?.seed?.isDynamic == true || colors.values.any { it.isDynamic }
}

data class ColorGenerate(val seed: Expr, val style: String, val contrast: Double)

data class FontFamilyDef(val system: String?, val files: List<FontFileDef>)

data class FontFileDef(val src: String, val weight: Int?, val italic: Boolean, val axes: Map<String, Float>)

data class TypeStyleDef(
  val font: String?,
  val size: Double?,
  val weight: Int?,
  val lineHeight: Double?,
  val letterSpacing: Double?,
  val transform: String?,
  val italic: Boolean?,
)

data class CornerSize(val value: Double, val percent: Boolean)

/** Corners in order top-start, top-end, bottom-end, bottom-start. */
data class ShapeDef(val corners: List<CornerSize>, val style: String)

data class BorderDef(val width: Double, val color: Expr)

sealed interface EasingDef {
  data class CubicBezier(val x1: Double, val y1: Double, val x2: Double, val y2: Double) : EasingDef

  data class Spring(val damping: Double, val stiffness: Double) : EasingDef
}

data class TransitionDef(val type: String, val from: String?, val durationMs: Int?, val easing: EasingDef?)

data class MotionDef(
  val durations: Map<String, Int>,
  val easings: Map<String, EasingDef>,
  val transitions: Map<String, TransitionDef>,
  val reduceMotion: String,
)

data class GlassDef(
  val tint: Expr?,
  val opacity: Double?,
  val blur: Double?,
  val vibrancy: Double?,
  val lensHeight: Double?,
  val lensAmount: Double?,
  val chromaticAberration: Boolean?,
  val depth: Boolean?,
)

data class GradientDef(val type: String, val angle: Double, val colors: List<Expr>, val albumGradient: Boolean)

data class EffectsDef(val glass: Map<String, GlassDef>, val blur: Map<String, Double>, val gradient: Map<String, GradientDef>)

/** A file or URL the tokens point at. */
data class AssetRef(val ref: String, val usedAt: String) {
  val isRemote
    get() = ref.startsWith("http://") || ref.startsWith("https://")
}

object TokenNames {
  val materialColors =
    setOf(
      "primary", "onPrimary", "primaryContainer", "onPrimaryContainer", "inversePrimary",
      "secondary", "onSecondary", "secondaryContainer", "onSecondaryContainer",
      "tertiary", "onTertiary", "tertiaryContainer", "onTertiaryContainer",
      "background", "onBackground", "surface", "onSurface", "surfaceVariant", "onSurfaceVariant",
      "surfaceTint", "inverseSurface", "inverseOnSurface", "error", "onError", "errorContainer",
      "onErrorContainer", "outline", "outlineVariant", "scrim", "surfaceBright", "surfaceDim",
      "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest", "surfaceContainerLow",
      "surfaceContainerLowest", "primaryFixed", "primaryFixedDim", "onPrimaryFixed",
      "onPrimaryFixedVariant", "secondaryFixed", "secondaryFixedDim", "onSecondaryFixed",
      "onSecondaryFixedVariant", "tertiaryFixed", "tertiaryFixedDim", "onTertiaryFixed",
      "onTertiaryFixedVariant",
    )

  val materialType =
    setOf(
      "displayLarge", "displayMedium", "displaySmall", "headlineLarge", "headlineMedium",
      "headlineSmall", "titleLarge", "titleMedium", "titleSmall", "bodyLarge", "bodyMedium",
      "bodySmall", "labelLarge", "labelMedium", "labelSmall",
    )

  val materialShapes = setOf("extraSmall", "small", "medium", "large", "extraLarge")

  val paletteStyles =
    setOf("tonalSpot", "neutral", "vibrant", "expressive", "rainbow", "fruitSalad", "monochrome", "content", "fidelity")

  val systemFonts =
    setOf("default", "serif", "sans-serif", "monospace", "cursive", "google-sans", "sans-flex", "outfit", "plus-jakarta-sans", "dot-gothic")

  val transforms = setOf("none", "uppercase", "lowercase", "capitalize")
  val shapeStyles = setOf("rounded", "cut", "squircle")
  val transitionTypes = setOf("none", "fade", "slide", "slide+fade", "scale", "scale+fade", "spring")
  val gradientTypes = setOf("linear", "radial", "sweep")
  val fontWeights =
    mapOf(
      "thin" to 100, "extraLight" to 200, "light" to 300, "normal" to 400, "regular" to 400,
      "medium" to 500, "semiBold" to 600, "bold" to 700, "extraBold" to 800, "black" to 900,
    )
  val sections = setOf("color", "font", "type", "shape", "space", "size", "border", "elevation", "motion", "effect")
}

internal object TokenTree {
  /** Deep merge: objects merge key by key, anything else in [over] replaces [base]. */
  fun merge(base: JsonObject, over: JsonObject): JsonObject {
    val out = base.toMutableMap()
    for ((k, v) in over) {
      val b = out[k]
      out[k] = if (b is JsonObject && v is JsonObject) merge(b, v) else v
    }
    return JsonObject(out)
  }

  /**
   * Looks up a dotted path. Keys may themselves contain dots ("echo.playerTitle"), so at each
   * level the longest matching key wins.
   */
  fun lookup(root: JsonObject, path: String): JsonElement? {
    val segs = path.split('.')
    var node: JsonElement = root
    var i = 0
    while (i < segs.size) {
      val obj = node as? JsonObject ?: return null
      var found = false
      for (j in segs.size downTo i + 1) {
        val key = segs.subList(i, j).joinToString(".")
        val next = obj[key]
        if (next != null) {
          node = next
          i = j
          found = true
          break
        }
      }
      if (!found) return null
    }
    return node
  }
}

/** Reads one mode's merged token tree into [ThemeTokens], reporting problems to [d]. */
internal class TokenReader(
  private val root: JsonObject,
  private val modeFile: String,
  private val d: Diagnostics,
  /** The unmerged mode file, so problems in values that came from tokens/base.json are reported there. */
  private val modeOnly: JsonObject? = null,
  private val baseFile: String = "tokens/base.json",
) {
  /** Which file a token path's value came from. */
  private fun fileFor(path: String): String {
    if (modeOnly == null) return modeFile
    val key = path.substringBefore('[')
    return if (key.isNotEmpty() && TokenTree.lookup(modeOnly, key) == null) baseFile else modeFile
  }

  private fun err(path: String, message: String) = d.error(fileFor(path), path, message)

  private fun warn(path: String, message: String) = d.warn(fileFor(path), path, message)

  val assets = mutableListOf<AssetRef>()

  fun read(): ThemeTokens {
    root.keys.filter { it !in TokenNames.sections }.forEach { warn(it, "Unknown token section, ignored") }
    return ThemeTokens(
      generate = readGenerate(),
      colors = readColors(),
      fonts = readFonts(),
      type = readType(),
      shapes = readShapes(),
      space = numberMap("space"),
      size = numberMap("size"),
      elevation = numberMap("elevation"),
      borders = readBorders(),
      motion = readMotion(),
      effects = readEffects(),
    )
  }

  // ---- references ----

  /** Parses [text] and resolves every reference in it. */
  fun resolve(text: String, path: String, stack: List<String> = emptyList()): Expr? {
    val parsed =
      try {
        ExprParser.parse(text)
      } catch (e: ExprParseException) {
        err(path, e.message ?: "Invalid value")
        return null
      }
    return resolveRefs(parsed, path, stack)
  }

  private fun resolveRefs(e: Expr, path: String, stack: List<String>): Expr? =
    when (e) {
      is Expr.Ref -> resolveRef(e.path, path, stack)
      is Expr.Call -> {
        val args = e.args.map { resolveRefs(it, path, stack) ?: return null }
        Expr.Call(e.name, args)
      }
      else -> e
    }

  private fun resolveRef(ref: String, path: String, stack: List<String>): Expr? {
    if (ref.startsWith("album.")) {
      val name = ref.removePrefix("album.")
      if (name !in ColorFunctions.albumColors) {
        err(path, "Unknown album color {$ref}; use one of ${ColorFunctions.albumColors.joinToString()}")
        return null
      }
      return Expr.Album(name)
    }
    if (ref in stack) {
      err(path, "Circular reference: ${(stack + ref).joinToString(" -> ")}")
      return null
    }
    val target = TokenTree.lookup(root, ref)
    val prim = target as? JsonPrimitive
    return when {
      target == null -> {
        err(path, "Reference {$ref} doesn't point at any token")
        null
      }
      prim == null -> {
        err(path, "Reference {$ref} points at a group, not a value")
        null
      }
      prim.isString -> resolve(prim.content, path, stack + ref)
      prim.numberOrNull() != null -> Expr.Num(prim.numberOrNull()!!)
      else -> {
        err(path, "Reference {$ref} must point at a color or number")
        null
      }
    }
  }

  /** A color value: literal, reference, album color or color function. */
  fun color(el: JsonElement?, path: String): Expr? {
    val p = el as? JsonPrimitive
    if (p == null || !p.isString) {
      err(path, "Must be a color string such as \"#FF2D95\" or \"{color.primary}\"")
      return null
    }
    val e = resolve(p.content, path) ?: return null
    return if (checkColor(e, path)) e else null
  }

  private fun checkColor(e: Expr, path: String): Boolean =
    when (e) {
      is Expr.Color, is Expr.Album -> true
      is Expr.Num -> {
        err(path, "Expected a color, got a number")
        false
      }
      is Expr.Ref -> false
      is Expr.Call -> {
        val arity = ColorFunctions.arity[e.name]
        when {
          arity == null -> {
            err(path, "Unknown function ${e.name}(); use one of ${ColorFunctions.arity.keys.joinToString()}")
            false
          }
          e.args.size != arity -> {
            err(path, "${e.name}() takes $arity argument(s), got ${e.args.size}")
            false
          }
          else -> {
            val colorArgs = if (e.name == "mix") 2 else 1
            e.args.withIndex().all { (i, a) ->
              if (i < colorArgs) checkColor(a, path)
              else (a is Expr.Num).also { ok -> if (!ok) err(path, "${e.name}() argument ${i + 1} must be a number") }
            }
          }
        }
      }
    }

  /** A number value: literal or a reference to one. */
  fun number(el: JsonElement?, path: String): Double? {
    val p = el as? JsonPrimitive
    if (p == null) {
      err(path, "Must be a number")
      return null
    }
    p.numberOrNull()?.let {
      return it
    }
    if (!p.isString) {
      err(path, "Must be a number")
      return null
    }
    return when (val e = resolve(p.content, path)) {
      is Expr.Num -> if (e.percent) e.value / 100 else e.value
      null -> null
      else -> {
        err(path, "Must be a number")
        null
      }
    }
  }

  private fun optNumber(obj: JsonObject, key: String, path: String) = obj[key]?.let { number(it, "$path.$key") }

  private fun optString(obj: JsonObject, key: String, path: String, allowed: Set<String>? = null): String? {
    val v = obj[key] ?: return null
    val p = v as? JsonPrimitive
    if (p == null || !p.isString) {
      err("$path.$key", "Must be a string")
      return null
    }
    if (allowed != null && p.content !in allowed) {
      err("$path.$key", "'${p.content}' isn't allowed; use one of ${allowed.joinToString()}")
      return null
    }
    return p.content
  }

  private fun optBool(obj: JsonObject, key: String, path: String): Boolean? {
    val v = obj[key] ?: return null
    return (v as? JsonPrimitive)?.boolOrNull() ?: run {
      err("$path.$key", "Must be true or false")
      null
    }
  }

  private fun section(name: String): JsonObject? {
    val v = root[name] ?: return null
    return v as? JsonObject ?: run {
      err(name, "Must be an object")
      null
    }
  }

  private fun obj(el: JsonElement, path: String): JsonObject? =
    el as? JsonObject ?: run {
      err(path, "Must be an object")
      null
    }

  // ---- sections ----

  private fun readGenerate(): ColorGenerate? {
    val g = section("color")?.get("generate") ?: return null
    val o = obj(g, "color.generate") ?: return null
    val seed = color(o["seed"], "color.generate.seed") ?: return null
    val style = optString(o, "style", "color.generate", TokenNames.paletteStyles) ?: "tonalSpot"
    val contrast = optNumber(o, "contrast", "color.generate") ?: 0.0
    if (contrast !in -1.0..1.0) err("color.generate.contrast", "Must be between -1 and 1")
    return ColorGenerate(seed, style, contrast)
  }

  private fun readColors(): Map<String, Expr> {
    val c = section("color") ?: return emptyMap()
    val out = linkedMapOf<String, Expr>()
    for ((k, v) in c) {
      when (k) {
        "generate" -> Unit
        "echo" -> obj(v, "color.echo")?.forEach { (ek, ev) -> color(ev, "color.echo.$ek")?.let { out["echo.$ek"] = it } }
        else -> {
          if (k !in TokenNames.materialColors) warn("color.$k", "Not a Material color role; put custom colors under color.echo")
          color(v, "color.$k")?.let { out[k] = it }
        }
      }
    }
    return out
  }

  private fun readFonts(): Map<String, FontFamilyDef> {
    val f = section("font") ?: return emptyMap()
    val out = linkedMapOf<String, FontFamilyDef>()
    for ((name, v) in f) {
      val path = "font.$name"
      val o = obj(v, path) ?: continue
      val system = optString(o, "system", path, TokenNames.systemFonts)
      val files = mutableListOf<FontFileDef>()
      val arr = o["files"]
      if (arr != null) {
        if (arr !is JsonArray) err("$path.files", "Must be a list")
        else
          arr.forEachIndexed { i, fe ->
            val fp = "$path.files[$i]"
            val fo = obj(fe, fp) ?: return@forEachIndexed
            val src = optString(fo, "src", fp)
            if (src == null) {
              err("$fp.src", "Required")
              return@forEachIndexed
            }
            if (!src.startsWith("https://") && !src.startsWith("http://") && !src.startsWith("assets/"))
              err("$fp.src", "Must be a file inside assets/ or an https URL")
            assets += AssetRef(src, "${fileFor("$fp.src")} $fp.src")
            val weight = optNumber(fo, "weight", fp)?.toInt()
            if (weight != null && weight !in 1..1000) err("$fp.weight", "Must be between 1 and 1000")
            val axes = (fo["axes"] as? JsonObject)?.mapNotNull { (ak, av) -> number(av, "$fp.axes.$ak")?.let { ak to it.toFloat() } }?.toMap() ?: emptyMap()
            files += FontFileDef(src, weight, optBool(fo, "italic", fp) ?: false, axes)
          }
      }
      if (system == null && files.isEmpty()) err(path, "Give either system or files")
      out[name] = FontFamilyDef(system, files)
    }
    return out
  }

  private fun readType(): Map<String, TypeStyleDef> {
    val t = section("type") ?: return emptyMap()
    val fonts = (root["font"] as? JsonObject)?.keys ?: emptySet()
    val out = linkedMapOf<String, TypeStyleDef>()
    for ((name, v) in t) {
      val path = "type.$name"
      if (name !in TokenNames.materialType && !name.startsWith("echo.")) warn(path, "Not a Material type style; custom styles start with echo.")
      val o = obj(v, path) ?: continue
      val font = optString(o, "font", path)
      if (font != null && font !in fonts) err("$path.font", "No font family named '$font' in the font section")
      val weight =
        when (val w = o["weight"]) {
          null -> null
          is JsonPrimitive ->
            if (w.isString) TokenNames.fontWeights[w.content] ?: run {
              err("$path.weight", "Unknown weight '${w.content}'")
              null
            } else number(w, "$path.weight")?.toInt()
          else -> null
        }
      val size = optNumber(o, "size", path)
      if (size != null && size <= 0) err("$path.size", "Must be greater than 0")
      out[name] =
        TypeStyleDef(
          font = font,
          size = size,
          weight = weight,
          lineHeight = optNumber(o, "lineHeight", path),
          letterSpacing = optNumber(o, "letterSpacing", path),
          transform = optString(o, "transform", path, TokenNames.transforms),
          italic = optBool(o, "italic", path),
        )
    }
    return out
  }

  private fun corner(el: JsonElement, path: String): CornerSize? {
    val p = el as? JsonPrimitive
    if (p != null && p.isString && p.content.trim().endsWith("%")) {
      val v = p.content.trim().removeSuffix("%").toDoubleOrNull()
      if (v == null || v !in 0.0..50.0) {
        err(path, "Percent corners must be between 0% and 50%")
        return null
      }
      return CornerSize(v, percent = true)
    }
    val v = number(el, path) ?: return null
    if (v < 0) err(path, "Must not be negative")
    return CornerSize(v, percent = false)
  }

  private fun readShapes(): Map<String, ShapeDef> {
    val s = section("shape") ?: return emptyMap()
    val out = linkedMapOf<String, ShapeDef>()
    for ((name, v) in s) {
      val path = "shape.$name"
      if (name !in TokenNames.materialShapes && !name.startsWith("echo.")) warn(path, "Not a Material shape; custom shapes start with echo.")
      val o = obj(v, path) ?: continue
      val corners: List<CornerSize>? =
        when {
          o["corners"] != null -> {
            val arr = o["corners"] as? JsonArray
            if (arr == null || arr.size != 4) {
              err("$path.corners", "Must list 4 corners: top-start, top-end, bottom-end, bottom-start")
              null
            } else arr.mapIndexed { i, c -> corner(c, "$path.corners[$i]") ?: return@mapIndexed null }.let { l -> if (l.any { it == null }) null else l.filterNotNull() }
          }
          o["corner"] != null -> corner(o["corner"]!!, "$path.corner")?.let { List(4) { _ -> it } }
          else -> {
            err(path, "Give corner or corners")
            null
          }
        }
      val style = optString(o, "style", path, TokenNames.shapeStyles) ?: "rounded"
      if (corners != null) out[name] = ShapeDef(corners, style)
    }
    return out
  }

  private fun numberMap(name: String): Map<String, Double> {
    val s = section(name) ?: return emptyMap()
    return s.mapNotNull { (k, v) -> number(v, "$name.$k")?.let { k to it } }.toMap()
  }

  private fun readBorders(): Map<String, BorderDef> {
    val s = section("border") ?: return emptyMap()
    val out = linkedMapOf<String, BorderDef>()
    for ((k, v) in s) {
      val path = "border.$k"
      val o = obj(v, path) ?: continue
      val width = optNumber(o, "width", path)
      val color = color(o["color"], "$path.color")
      if (width == null) err("$path.width", "Required")
      if (width != null && color != null) out[k] = BorderDef(width, color)
    }
    return out
  }

  private fun easing(el: JsonElement, path: String, depth: Int = 0): EasingDef? {
    if (depth > 8) {
      err(path, "Too many nested references")
      return null
    }
    val p = el as? JsonPrimitive
    if (p != null && p.isString) {
      val s = p.content.trim()
      if (s.startsWith("{") && s.endsWith("}")) {
        val target = TokenTree.lookup(root, s.removeSurrounding("{", "}"))
        if (target == null) {
          err(path, "Reference $s doesn't point at any token")
          return null
        }
        return easing(target, path, depth + 1)
      }
      val m = Regex("^cubic-bezier\\(([^)]*)\\)$").find(s)
      val nums = m?.groupValues?.get(1)?.split(',')?.map { it.trim().toDoubleOrNull() }
      if (nums == null || nums.size != 4 || nums.any { it == null }) {
        err(path, "Use \"cubic-bezier(x1, y1, x2, y2)\" or { \"spring\": { ... } }")
        return null
      }
      return EasingDef.CubicBezier(nums[0]!!, nums[1]!!, nums[2]!!, nums[3]!!)
    }
    val spring = (el as? JsonObject)?.get("spring") as? JsonObject
    if (spring == null) {
      err(path, "Use \"cubic-bezier(x1, y1, x2, y2)\" or { \"spring\": { ... } }")
      return null
    }
    val damping = optNumber(spring, "damping", "$path.spring") ?: 1.0
    val stiffness = optNumber(spring, "stiffness", "$path.spring") ?: 1500.0
    if (damping <= 0 || stiffness <= 0) err("$path.spring", "damping and stiffness must be greater than 0")
    return EasingDef.Spring(damping, stiffness)
  }

  private fun readMotion(): MotionDef {
    val m = section("motion") ?: return MotionDef(emptyMap(), emptyMap(), emptyMap(), "respect")
    val durations =
      (m["duration"] as? JsonObject)?.mapNotNull { (k, v) -> number(v, "motion.duration.$k")?.let { k to it.toInt() } }?.toMap() ?: emptyMap()
    val easings = (m["easing"] as? JsonObject)?.mapNotNull { (k, v) -> easing(v, "motion.easing.$k")?.let { k to it } }?.toMap() ?: emptyMap()
    val transitions = linkedMapOf<String, TransitionDef>()
    (m["transition"] as? JsonObject)?.forEach { (k, v) ->
      val path = "motion.transition.$k"
      val o = obj(v, path) ?: return@forEach
      val type = optString(o, "type", path, TokenNames.transitionTypes) ?: return@forEach
      transitions[k] =
        TransitionDef(
          type = type,
          from = optString(o, "from", path, setOf("start", "end", "top", "bottom")),
          durationMs = optNumber(o, "duration", path)?.toInt(),
          easing = o["easing"]?.let { easing(it, "$path.easing") },
        )
    }
    val reduce = optString(m, "reduceMotion", "motion", setOf("respect", "ignore")) ?: "respect"
    return MotionDef(durations, easings, transitions, reduce)
  }

  private fun readEffects(): EffectsDef {
    val e = section("effect") ?: return EffectsDef(emptyMap(), emptyMap(), emptyMap())
    val glass = linkedMapOf<String, GlassDef>()
    (e["glass"] as? JsonObject)?.forEach { (k, v) ->
      val path = "effect.glass.$k"
      val o = obj(v, path) ?: return@forEach
      glass[k] =
        GlassDef(
          tint = o["tint"]?.let { color(it, "$path.tint") },
          opacity = optNumber(o, "opacity", path),
          blur = optNumber(o, "blur", path),
          vibrancy = optNumber(o, "vibrancy", path),
          lensHeight = optNumber(o, "lensHeight", path),
          lensAmount = optNumber(o, "lensAmount", path),
          chromaticAberration = optBool(o, "chromaticAberration", path),
          depth = optBool(o, "depth", path),
        )
    }
    val blur = (e["blur"] as? JsonObject)?.mapNotNull { (k, v) -> number(v, "effect.blur.$k")?.let { k to it } }?.toMap() ?: emptyMap()
    val gradient = linkedMapOf<String, GradientDef>()
    (e["gradient"] as? JsonObject)?.forEach { (k, v) ->
      val path = "effect.gradient.$k"
      val o = obj(v, path) ?: return@forEach
      val type = optString(o, "type", path, TokenNames.gradientTypes) ?: "linear"
      val angle = optNumber(o, "angle", path) ?: 0.0
      val c = o["colors"]
      val isAlbum = c is JsonPrimitive && c.isString && c.content.trim() == "{album.gradient}"
      val colors =
        when {
          isAlbum -> emptyList()
          c is JsonArray && c.size >= 2 -> c.mapIndexedNotNull { i, ce -> color(ce, "$path.colors[$i]") }
          else -> {
            err("$path.colors", "Give at least 2 colors, or \"{album.gradient}\"")
            emptyList()
          }
        }
      gradient[k] = GradientDef(type, angle, colors, isAlbum)
    }
    return EffectsDef(glass, blur, gradient)
  }
}
