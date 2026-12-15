package echo.music.echoui

import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Read access to the files of a theme, wherever they live. Paths use '/' and are relative to the theme root. */
interface ThemeSource {
  fun exists(path: String): Boolean

  fun read(path: String): ByteArray

  /** Every file path in the theme. */
  fun list(): List<String>
}

class DirectorySource(val root: File) : ThemeSource {
  private val canonicalRoot = root.canonicalFile

  private fun file(path: String): File {
    val f = File(canonicalRoot, path).canonicalFile
    require(f.path.startsWith(canonicalRoot.path + File.separator)) { "Path leaves the theme folder: $path" }
    return f
  }

  override fun exists(path: String) = runCatching { file(path).isFile }.getOrDefault(false)

  override fun read(path: String) = file(path).readBytes()

  override fun list() =
    canonicalRoot.walkTopDown().filter { it.isFile }.map { it.relativeTo(canonicalRoot).invariantSeparatorsPath }.sorted().toList()
}

class ArchiveException(message: String) : IOException(message)

/**
 * Reads and writes `.echoui` archives.
 *
 * There's no fixed size limit, but extraction rejects archives that look like zip bombs (very high
 * compression ratio on a large output), too many entries, and entries whose path would leave the
 * destination folder.
 */
object EchoUiArchive {
  const val EXTENSION = "echoui"
  const val MIME_TYPE = "application/vnd.echomusic.echoui+zip"

  data class Limits(
    val maxEntries: Int = 10_000,
    /** Ratio checks only start once this many bytes have been written. */
    val ratioCheckAfterBytes: Long = 64L * 1024 * 1024,
    val maxRatio: Long = 100,
  )

  /** Extracts [input] into [dest], which must be empty or missing. Returns the extracted file paths. */
  fun extract(input: InputStream, dest: File, limits: Limits = Limits()): List<String> {
    if (dest.exists() && (dest.listFiles()?.isNotEmpty() == true)) throw ArchiveException("Destination is not empty")
    dest.mkdirs()
    val root = dest.canonicalFile
    val counting = CountingInputStream(input)
    val written = mutableListOf<String>()
    var total = 0L
    ZipInputStream(counting).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: break
        val name = safeName(entry.name)
        if (entry.isDirectory) continue
        if (written.size >= limits.maxEntries) throw ArchiveException("Too many files in archive (more than ${limits.maxEntries})")
        val out = File(root, name).canonicalFile
        if (!out.path.startsWith(root.path + File.separator)) throw ArchiveException("Entry leaves the archive: ${entry.name}")
        if (out.exists()) throw ArchiveException("Duplicate entry: ${entry.name}")
        out.parentFile.mkdirs()
        out.outputStream().use { os ->
          val buf = ByteArray(64 * 1024)
          while (true) {
            val n = zip.read(buf)
            if (n < 0) break
            os.write(buf, 0, n)
            total += n
            if (total > limits.ratioCheckAfterBytes && total / maxOf(counting.count, 1) > limits.maxRatio)
              throw ArchiveException("Archive expands too much; it looks like a zip bomb")
          }
        }
        written += name
      }
    }
    if (written.isEmpty()) throw ArchiveException("Not a theme archive (no files)")
    return written
  }

  /** Packs every file under [dir] into [out]. Paths are stored with '/' and sorted, so output is reproducible. */
  fun pack(dir: File, out: File) {
    val source = DirectorySource(dir)
    ZipOutputStream(out.outputStream().buffered()).use { zip ->
      for (path in source.list()) {
        val e = ZipEntry(path)
        e.time = ZIP_EPOCH
        zip.putNextEntry(e)
        zip.write(source.read(path))
        zip.closeEntry()
      }
    }
  }

  /** 1980-01-01, the earliest time a zip entry can hold; fixed so packing is reproducible. */
  private val ZIP_EPOCH = java.util.GregorianCalendar(1980, 0, 1, 0, 0, 0).timeInMillis

  internal fun safeName(raw: String): String {
    val n = raw.replace('\\', '/')
    if (n.startsWith("/") || Regex("^[A-Za-z]:").containsMatchIn(n)) throw ArchiveException("Absolute path in archive: $raw")
    val parts = n.split('/').filter { it.isNotEmpty() && it != "." }
    if (parts.any { it == ".." }) throw ArchiveException("Path leaves the archive: $raw")
    if (parts.isEmpty()) throw ArchiveException("Empty path in archive")
    return parts.joinToString("/")
  }

  private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
    var count = 0L

    override fun read(): Int = super.read().also { if (it >= 0) count++ }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }

    override fun skip(n: Long): Long = super.skip(n).also { count += it }
  }
}
