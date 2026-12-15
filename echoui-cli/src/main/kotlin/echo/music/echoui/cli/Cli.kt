package echo.music.echoui.cli

import echo.music.echoui.ArchiveException
import echo.music.echoui.CURRENT_SCHEMA_VERSION
import echo.music.echoui.DirectorySource
import echo.music.echoui.EchoUiArchive
import java.io.File
import java.io.IOException
import java.io.PrintStream
import java.nio.file.Files

/** The `echoui` command line. [run] returns the process exit code. */
class Cli(
  private val out: PrintStream,
  private val err: PrintStream,
  private val cwd: File = File(System.getProperty("user.dir")),
) {
  companion object {
    const val VERSION = "0.1.0"

    const val EXIT_OK = 0
    const val EXIT_INVALID = 1
    const val EXIT_USAGE = 2

    private val ID = Regex("^[a-z0-9_]+(\\.[a-z0-9_]+)+$")

    private val commands =
      linkedMapOf(
        "init" to "Create a theme source folder from a template",
        "validate" to "Check a theme folder or .echoui file",
        "pack" to "Build a .echoui file from a theme folder",
        "unpack" to "Extract a .echoui file into a folder",
      )

    private val usage =
      mapOf(
        "init" to
          """
          |Usage: echoui init <dir> [--template minimal|full] [--id <id>] [--name <name>]
          |
          |Creates a new theme source folder. The folder must be empty or not exist yet.
          |
          |Options:
          |  --template <t>  minimal (default): dark mode, a few colors, one preview image
          |                  full: light and dark modes, tokens/base.json and every token section
          |  --id <id>       Theme id, reverse-domain style (default: dev.example.<dir name>)
          |  --name <name>   Display name, 1 to 40 characters (default: from the folder name)
          """,
        "validate" to
          """
          |Usage: echoui validate <dir | file.echoui> [--json] [--app-version <version>]
          |
          |Checks a theme source folder or a packed .echoui file and lists every problem by file.
          |In a folder, .yaml and .yml files are read as their .json counterparts. An .echoui file is
          |checked exactly as the app reads it.
          |
          |Options:
          |  --json                   Print a JSON report instead of text
          |  --app-version <version>  Warn if the theme needs a newer app than this
          |
          |Exit codes: 0 valid (warnings allowed), 1 errors found, 2 usage or IO error.
          """,
        "pack" to
          """
          |Usage: echoui pack <dir> [-o <file.echoui>] [--force]
          |
          |Validates the folder, then builds a .echoui file. Refuses to pack when there are errors.
          |YAML files become JSON in the archive; hidden files and OS clutter are left out. The same
          |input always gives a byte-identical archive.
          |
          |Options:
          |  -o, --output <file>  Where to write (default: <id>-<version>.echoui in the current folder)
          |  --force              Overwrite the output file if it exists
          """,
        "unpack" to
          """
          |Usage: echoui unpack <file.echoui> <dir>
          |
          |Extracts a .echoui file into a folder for editing. The folder must be empty or not exist.
          """,
      )
  }

  fun run(args: List<String>): Int =
    try {
      dispatch(args)
    } catch (e: UsageException) {
      err.println("echoui: ${e.message}")
      err.println("Run 'echoui --help' for usage.")
      EXIT_USAGE
    } catch (e: CliIoException) {
      err.println("echoui: ${e.message}")
      EXIT_USAGE
    } catch (e: IOException) {
      err.println("echoui: ${e.message ?: e.javaClass.simpleName}")
      EXIT_USAGE
    }

  private fun dispatch(args: List<String>): Int {
    val command = args.firstOrNull()
    if (command == null || command == "--help" || command == "-h" || command == "help") {
      val topic = if (command == "help") args.getOrNull(1) else null
      if (topic != null) return help(topic)
      printMainHelp(if (command == null) err else out)
      return if (command == null) EXIT_USAGE else EXIT_OK
    }
    if (command == "--version" || command == "-V") {
      out.println("echoui $VERSION (schema version $CURRENT_SCHEMA_VERSION)")
      return EXIT_OK
    }
    val rest = args.drop(1)
    if (command in commands && ("--help" in rest || "-h" in rest)) return help(command)
    return when (command) {
      "init" -> init(rest)
      "validate" -> validate(rest)
      "pack" -> pack(rest)
      "unpack" -> unpack(rest)
      else -> throw UsageException("Unknown command '$command'")
    }
  }

  private fun help(command: String): Int {
    val text = usage[command] ?: throw UsageException("Unknown command '$command'")
    out.println(text.trimMargin().trimEnd())
    return EXIT_OK
  }

  private fun printMainHelp(to: PrintStream) {
    to.println("echoui $VERSION: tools for EchoUI themes")
    to.println()
    to.println("Usage: echoui <command> [options]")
    to.println()
    to.println("Commands:")
    commands.forEach { (name, text) -> to.println("  ${name.padEnd(10)}$text") }
    to.println()
    to.println("Options:")
    to.println("  --help, -h     Show help; 'echoui <command> --help' for one command")
    to.println("  --version, -V  Show the version")
    to.println()
    to.println("Exit codes: 0 ok, 1 validation errors, 2 usage or IO error.")
  }

  private fun file(path: String): File =
    File(path).let { if (it.isAbsolute) it else File(cwd, path) }

  private fun requireCount(a: Args, command: String, vararg names: String) {
    if (a.positional.size < names.size)
      throw UsageException("$command: missing ${names[a.positional.size]}")
    if (a.positional.size > names.size)
      throw UsageException("$command: unexpected argument '${a.positional[names.size]}'")
  }

  /** [f] as the user would type it: relative to the current folder when it's inside it. */
  private fun show(f: File): String {
    val base = cwd.absoluteFile.normalize()
    val abs = f.absoluteFile.normalize()
    return if (abs.startsWith(base) && abs != base) abs.relativeTo(base).path else abs.path
  }

  private fun isEmptyOrMissing(dir: File) =
    !dir.exists() || (dir.isDirectory && dir.list()?.isEmpty() == true)

  // ---- init ----

  private fun init(argv: List<String>): Int {
    val a = Args.parse(argv, valueOptions = setOf("template", "id", "name"))
    requireCount(a, "init", "<dir>")
    val dir = file(a.positional[0])
    val template = a.value("template") ?: "minimal"
    if (template !in Templates.names)
      throw UsageException(
        "init: unknown template '$template'; use ${Templates.names.joinToString(" or ")}",
      )
    val folderName = dir.absoluteFile.normalize().name
    val id = a.value("id") ?: defaultId(folderName)
    if (id.length !in 3..100 || !ID.matches(id))
      throw UsageException(
        "init: id '$id' must look like dev.example.mytheme (lowercase letters, digits, _ and dots)",
      )
    val name = a.value("name") ?: defaultName(folderName)
    if (name.isBlank() || name.length > 40)
      throw UsageException("init: name must be 1 to 40 characters")
    if (!isEmptyOrMissing(dir)) throw CliIoException("init: ${show(dir)} is not empty")

    val files = Templates.files(template, id, name)
    for ((path, bytes) in files) {
      val f = File(dir, path)
      f.parentFile.mkdirs()
      f.writeBytes(bytes)
    }
    out.println("Created $template theme '$name' ($id) in ${show(dir)}")
    files.keys.forEach { out.println("  $it") }
    out.println()
    out.println("Next: edit the files, then run")
    out.println("  echoui validate ${a.positional[0]}")
    out.println("  echoui pack ${a.positional[0]}")
    return EXIT_OK
  }

  private fun defaultId(folder: String): String {
    val slug =
      folder
        .lowercase()
        .map { if (it in 'a'..'z' || it in '0'..'9') it else '_' }
        .joinToString("")
        .trim('_')
        .ifEmpty { "mytheme" }
    return "dev.example.${slug.take(80)}"
  }

  private fun defaultName(folder: String): String {
    val words = folder.split('-', '_', '.', ' ').filter { it.isNotBlank() }
    val name =
      words.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }.ifEmpty { "My Theme" }
    return name.take(40).trim()
  }

  // ---- validate ----

  private fun validate(argv: List<String>): Int {
    val a = Args.parse(argv, valueOptions = setOf("app-version"), flagOptions = setOf("json"))
    requireCount(a, "validate", "<dir | file.echoui>")
    val target = file(a.positional[0])
    val appVersion = a.value("app-version")
    val report =
      when {
        target.isDirectory -> Validation.directory(target, appVersion)
        target.isFile -> Validation.archive(target, appVersion)
        else -> throw CliIoException("validate: ${show(target)} doesn't exist")
      }
    if (a.flag("json")) report.printJson(out) else report.printText(out)
    return if (report.ok) EXIT_OK else EXIT_INVALID
  }

  // ---- pack ----

  private fun pack(argv: List<String>): Int {
    val a =
      Args.parse(
        argv,
        valueOptions = setOf("output"),
        flagOptions = setOf("force"),
        short = mapOf("o" to "output"),
      )
    requireCount(a, "pack", "<dir>")
    val dir = file(a.positional[0])
    if (!dir.isDirectory) throw CliIoException("pack: ${show(dir)} is not a folder")

    val source = ProjectSource(DirectorySource(dir))
    val report = Validation.source(source)
    val manifest = report.manifest
    if (!report.ok || manifest == null) {
      report.printText(out)
      err.println("echoui: not packed; fix the errors above first")
      return EXIT_INVALID
    }

    val output =
      a.value("output")?.let { file(it) }
        ?: File(cwd, "${manifest.id}-${manifest.version}.${EchoUiArchive.EXTENSION}")
    if (output.isDirectory) throw CliIoException("pack: ${show(output)} is a folder")
    if (output.exists() && !a.flag("force"))
      throw CliIoException("pack: ${show(output)} already exists; use --force to overwrite")

    val staging = Files.createTempDirectory("echoui-pack").toFile()
    try {
      val paths = source.list()
      for (path in paths) {
        val f = File(staging, path)
        f.parentFile.mkdirs()
        f.writeBytes(source.read(path))
      }
      output.absoluteFile.parentFile?.mkdirs()
      val tmpOut = File(output.absoluteFile.parentFile, ".${output.name}.tmp")
      try {
        EchoUiArchive.pack(staging, tmpOut)
        Files.move(
          tmpOut.toPath(),
          output.toPath(),
          java.nio.file.StandardCopyOption.REPLACE_EXISTING,
        )
      } finally {
        tmpOut.delete()
      }
      if (report.warnings.isNotEmpty()) {
        report.printText(out)
        out.println()
      }
      val converted = paths.count { source.isConverted(it) }
      val note = if (converted > 0) ", ${converted} converted from YAML" else ""
      out.println(
        "Packed ${manifest.name} (${manifest.id} ${manifest.version}): ${paths.size} files$note",
      )
      out.println("  ${show(output)} (${output.length()} bytes)")
      return EXIT_OK
    } finally {
      staging.deleteRecursively()
    }
  }

  // ---- unpack ----

  private fun unpack(argv: List<String>): Int {
    val a = Args.parse(argv)
    requireCount(a, "unpack", "<file.echoui>", "<dir>")
    val input = file(a.positional[0])
    val dir = file(a.positional[1])
    if (!input.isFile) throw CliIoException("unpack: ${show(input)} doesn't exist")
    if (!isEmptyOrMissing(dir)) throw CliIoException("unpack: ${show(dir)} is not empty")
    val existed = dir.exists()
    // Removes whatever a rejected archive left behind.
    fun cleanUp() {
      if (existed) dir.listFiles()?.forEach { it.deleteRecursively() } else dir.deleteRecursively()
    }
    val files =
      try {
        input.inputStream().buffered().use { EchoUiArchive.extract(it, dir) }
      } catch (e: ArchiveException) {
        err.println("echoui: unpack: ${e.message}")
        cleanUp()
        return EXIT_INVALID
      } catch (e: java.util.zip.ZipException) {
        err.println("echoui: unpack: not a valid zip archive: ${e.message}")
        cleanUp()
        return EXIT_INVALID
      }
    out.println("Unpacked ${files.size} files into ${show(dir)}")
    return EXIT_OK
  }
}
