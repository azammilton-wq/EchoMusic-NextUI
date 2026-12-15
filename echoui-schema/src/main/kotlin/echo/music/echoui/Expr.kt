package echo.music.echoui

/**
 * A token value expression, as written in theme files.
 *
 * Grammar:
 * ```
 * expr   := ref | color | number | call
 * ref    := '{' path '}'                 e.g. {color.primary}, {album.vibrant}
 * color  := '#' 6 or 8 hex digits         #RRGGBB or #AARRGGBB
 * number := -?digits(.digits)?%?
 * call   := name '(' expr (',' expr)* ')'
 * ```
 */
sealed interface Expr {
  /** A fixed ARGB color. */
  data class Color(val argb: Int) : Expr

  data class Num(val value: Double, val percent: Boolean = false) : Expr

  /** An unresolved reference to another token. Only appears before resolution. */
  data class Ref(val path: String) : Expr

  /** A color taken from the current track's artwork at runtime. */
  data class Album(val name: String) : Expr

  data class Call(val name: String, val args: List<Expr>) : Expr

  /** True if the value depends on the current track and must be re-evaluated when it changes. */
  val isDynamic: Boolean
    get() =
      when (this) {
        is Album -> true
        is Call -> args.any { it.isDynamic }
        else -> false
      }
}

class ExprParseException(message: String) : Exception(message)

object ExprParser {
  fun parse(text: String): Expr {
    val p = Cursor(text.trim())
    val e = p.expr()
    p.skipSpace()
    if (!p.atEnd) throw ExprParseException("Unexpected '${p.rest}' in \"$text\"")
    return e
  }

  private class Cursor(val s: String) {
    var i = 0
    val atEnd
      get() = i >= s.length

    val rest
      get() = s.substring(i)

    fun skipSpace() {
      while (!atEnd && s[i].isWhitespace()) i++
    }

    fun expr(): Expr {
      skipSpace()
      if (atEnd) throw ExprParseException("Expected a value in \"$s\"")
      val c = s[i]
      return when {
        c == '{' -> ref()
        c == '#' -> color()
        c == '-' || c.isDigit() || c == '.' -> number()
        c.isLetter() -> call()
        else -> throw ExprParseException("Unexpected '$c' in \"$s\"")
      }
    }

    private fun ref(): Expr {
      val end = s.indexOf('}', i)
      if (end < 0) throw ExprParseException("Missing '}' in \"$s\"")
      val path = s.substring(i + 1, end).trim()
      if (path.isEmpty() || !path.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' })
        throw ExprParseException("Invalid reference {$path}")
      i = end + 1
      return Expr.Ref(path)
    }

    private fun color(): Expr {
      val start = i + 1
      var j = start
      while (j < s.length && s[j].isLetterOrDigit()) j++
      val hex = s.substring(start, j)
      i = j
      return Expr.Color(parseHexColor(hex) ?: throw ExprParseException("Invalid color #$hex"))
    }

    private fun number(): Expr {
      val start = i
      if (s[i] == '-') i++
      while (!atEnd && (s[i].isDigit() || s[i] == '.')) i++
      val v = s.substring(start, i).toDoubleOrNull() ?: throw ExprParseException("Invalid number in \"$s\"")
      val percent = !atEnd && s[i] == '%'
      if (percent) i++
      return Expr.Num(v, percent)
    }

    private fun call(): Expr {
      val start = i
      while (!atEnd && (s[i].isLetterOrDigit() || s[i] == '_')) i++
      val name = s.substring(start, i)
      skipSpace()
      if (atEnd || s[i] != '(') throw ExprParseException("Unknown value '$name' in \"$s\"")
      i++
      val args = mutableListOf<Expr>()
      skipSpace()
      if (!atEnd && s[i] == ')') {
        i++
        return Expr.Call(name, args)
      }
      while (true) {
        args += expr()
        skipSpace()
        if (atEnd) throw ExprParseException("Missing ')' in \"$s\"")
        when (s[i]) {
          ',' -> i++
          ')' -> {
            i++
            return Expr.Call(name, args)
          }
          else -> throw ExprParseException("Unexpected '${s[i]}' in \"$s\"")
        }
      }
    }
  }
}

/** Parses RRGGBB or AARRGGBB. Returns null if invalid. */
fun parseHexColor(hex: String): Int? {
  val h = hex.removePrefix("#")
  if (h.length != 6 && h.length != 8) return null
  if (!h.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
  val v = h.toLong(16)
  return if (h.length == 6) (0xFF000000 or v).toInt() else v.toInt()
}

/** Color functions a theme can use, with their argument counts. */
object ColorFunctions {
  val arity = mapOf("alpha" to 2, "lighten" to 2, "darken" to 2, "mix" to 3, "onColor" to 1)

  /** Album color names available as {album.<name>}. */
  val albumColors =
    setOf("dominant", "vibrant", "vibrantDark", "vibrantLight", "muted", "mutedDark", "mutedLight")

  /**
   * Evaluates a resolved color expression to ARGB.
   *
   * @param album current album colors by name, or null when no artwork is loaded
   * @param fallback used for album colors that aren't available
   */
  fun evaluate(expr: Expr, album: Map<String, Int>?, fallback: Int): Int =
    when (expr) {
      is Expr.Color -> expr.argb
      is Expr.Album -> album?.get(expr.name) ?: fallback
      is Expr.Call -> call(expr, album, fallback)
      is Expr.Num -> throw IllegalArgumentException("Expected a color, got a number")
      is Expr.Ref -> throw IllegalStateException("Unresolved reference {${expr.path}}")
    }

  private fun call(c: Expr.Call, album: Map<String, Int>?, fallback: Int): Int {
    fun color(i: Int) = evaluate(c.args[i], album, fallback)

    fun num(i: Int): Double {
      val n = c.args[i] as? Expr.Num ?: throw IllegalArgumentException("${c.name}: argument ${i + 1} must be a number")
      return if (n.percent) n.value / 100.0 else n.value
    }
    return when (c.name) {
      "alpha" -> ColorMath.withAlpha(color(0), num(1))
      "lighten" -> ColorMath.lighten(color(0), num(1))
      "darken" -> ColorMath.lighten(color(0), -num(1))
      "mix" -> ColorMath.mix(color(0), color(1), num(2))
      "onColor" -> ColorMath.onColor(color(0))
      else -> throw IllegalArgumentException("Unknown function ${c.name}")
    }
  }
}

object ColorMath {
  fun a(c: Int) = (c ushr 24) and 0xFF

  fun r(c: Int) = (c shr 16) and 0xFF

  fun g(c: Int) = (c shr 8) and 0xFF

  fun b(c: Int) = c and 0xFF

  fun argb(a: Int, r: Int, g: Int, b: Int) =
    (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

  fun withAlpha(c: Int, alpha: Double) = argb((alpha.coerceIn(0.0, 1.0) * 255).toInt(), r(c), g(c), b(c))

  fun mix(c1: Int, c2: Int, ratio: Double): Int {
    val t = ratio.coerceIn(0.0, 1.0)
    fun lerp(x: Int, y: Int) = (x + (y - x) * t).toInt()
    return argb(lerp(a(c1), a(c2)), lerp(r(c1), r(c2)), lerp(g(c1), g(c2)), lerp(b(c1), b(c2)))
  }

  /** Shifts HSL lightness by [amount] (−1 to 1). */
  fun lighten(c: Int, amount: Double): Int {
    val hsl = toHsl(c)
    hsl[2] = (hsl[2] + amount).coerceIn(0.0, 1.0)
    return fromHsl(a(c), hsl)
  }

  /** Relative luminance per WCAG. */
  fun luminance(c: Int): Double {
    fun ch(v: Int): Double {
      val s = v / 255.0
      return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * ch(r(c)) + 0.7152 * ch(g(c)) + 0.0722 * ch(b(c))
  }

  /** Black or white, whichever contrasts more with [c]. */
  fun onColor(c: Int): Int {
    val l = luminance(c)
    val contrastWhite = 1.05 / (l + 0.05)
    val contrastBlack = (l + 0.05) / 0.05
    return if (contrastWhite >= contrastBlack) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
  }

  private fun toHsl(c: Int): DoubleArray {
    val rf = r(c) / 255.0
    val gf = g(c) / 255.0
    val bf = b(c) / 255.0
    val max = maxOf(rf, gf, bf)
    val min = minOf(rf, gf, bf)
    val l = (max + min) / 2
    if (max == min) return doubleArrayOf(0.0, 0.0, l)
    val d = max - min
    val s = if (l > 0.5) d / (2 - max - min) else d / (max + min)
    val h =
      when (max) {
        rf -> ((gf - bf) / d + (if (gf < bf) 6 else 0))
        gf -> ((bf - rf) / d + 2)
        else -> ((rf - gf) / d + 4)
      } / 6
    return doubleArrayOf(h, s, l)
  }

  private fun fromHsl(alpha: Int, hsl: DoubleArray): Int {
    val (h, s, l) = Triple(hsl[0], hsl[1], hsl[2])
    if (s == 0.0) {
      val v = (l * 255).toInt()
      return argb(alpha, v, v, v)
    }
    fun hue(p: Double, q: Double, t0: Double): Double {
      var t = t0
      if (t < 0) t += 1
      if (t > 1) t -= 1
      return when {
        t < 1.0 / 6 -> p + (q - p) * 6 * t
        t < 1.0 / 2 -> q
        t < 2.0 / 3 -> p + (q - p) * (2.0 / 3 - t) * 6
        else -> p
      }
    }
    val q = if (l < 0.5) l * (1 + s) else l + s - l * s
    val p = 2 * l - q
    return argb(
      alpha,
      (hue(p, q, h + 1.0 / 3) * 255).toInt(),
      (hue(p, q, h) * 255).toInt(),
      (hue(p, q, h - 1.0 / 3) * 255).toInt(),
    )
  }
}
