package echo.music.echoui.cli

/** Wrong command line. Reported with exit code 2. */
class UsageException(message: String) : Exception(message)

/** An IO or environment problem (missing file, non-empty folder). Reported with exit code 2. */
class CliIoException(message: String) : Exception(message)

/** Parsed command line of one command: positional arguments, plus options by their long name. */
class Args(
  val positional: List<String>,
  private val values: Map<String, String>,
  private val flags: Set<String>,
) {
  fun flag(name: String) = name in flags

  fun value(name: String): String? = values[name]

  companion object {
    /**
     * Parses [args]. [valueOptions] and [flagOptions] hold long names without dashes; [short] maps
     * a one-letter alias ("o") to a long name. Accepts `--name value`, `--name=value` and `--` to
     * end options.
     */
    fun parse(
      args: List<String>,
      valueOptions: Set<String> = emptySet(),
      flagOptions: Set<String> = emptySet(),
      short: Map<String, String> = emptyMap(),
    ): Args {
      val positional = mutableListOf<String>()
      val values = linkedMapOf<String, String>()
      val flags = mutableSetOf<String>()
      var i = 0
      var optionsDone = false
      while (i < args.size) {
        val a = args[i++]
        if (optionsDone || a == "-" || !a.startsWith("-")) {
          positional += a
          continue
        }
        if (a == "--") {
          optionsDone = true
          continue
        }
        val body = if (a.startsWith("--")) a.substring(2) else a.substring(1)
        val rawName = body.substringBefore('=')
        val inline = if ('=' in body) body.substringAfter('=') else null
        val name =
          if (a.startsWith("--")) rawName
          else short[rawName] ?: throw UsageException("Unknown option $a")
        when (name) {
          in flagOptions -> {
            if (inline != null) throw UsageException("Option --$name takes no value")
            flags += name
          }
          in valueOptions -> {
            val v =
              inline
                ?: args.getOrNull(i++)?.takeUnless { it.startsWith("--") }
                ?: throw UsageException("Option --$name needs a value")
            if (name in values) throw UsageException("Option --$name given twice")
            values[name] = v
          }
          else -> throw UsageException("Unknown option $a")
        }
      }
      return Args(positional, values, flags)
    }
  }
}
