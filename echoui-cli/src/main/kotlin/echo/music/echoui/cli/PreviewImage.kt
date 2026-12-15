package echo.music.echoui.cli

import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/** Draws a simple placeholder preview: a gradient background with a player sketch on top. */
object PreviewImage {
  const val WIDTH = 360
  const val HEIGHT = 780

  /** Returns PNG bytes. Colors are 0xRRGGBB. */
  fun render(top: Int, bottom: Int, accent: Int, foreground: Int): ByteArray {
    val img = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB)
    val g = img.createGraphics()
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
      g.paint = GradientPaint(0f, 0f, Color(top), 0f, HEIGHT.toFloat(), Color(bottom))
      g.fillRect(0, 0, WIDTH, HEIGHT)

      // Artwork
      val art = 280.0
      val artX = (WIDTH - art) / 2
      g.paint =
        GradientPaint(artX.toFloat(), 120f, Color(accent), (artX + art).toFloat(), 400f, Color(top))
      g.fill(RoundRectangle2D.Double(artX, 120.0, art, art, 48.0, 48.0))

      // Title and artist lines
      g.color = Color(foreground)
      g.fill(RoundRectangle2D.Double(artX, 440.0, 200.0, 18.0, 18.0, 18.0))
      g.color = withAlpha(foreground, 0x99)
      g.fill(RoundRectangle2D.Double(artX, 470.0, 130.0, 12.0, 12.0, 12.0))

      // Seek bar
      g.color = withAlpha(foreground, 0x40)
      g.fill(RoundRectangle2D.Double(artX, 520.0, art, 6.0, 6.0, 6.0))
      g.color = Color(accent)
      g.fill(RoundRectangle2D.Double(artX, 520.0, art * 0.4, 6.0, 6.0, 6.0))

      // Play button
      g.fill(Ellipse2D.Double((WIDTH - 72) / 2.0, 570.0, 72.0, 72.0))
    } finally {
      g.dispose()
    }
    val out = ByteArrayOutputStream()
    ImageIO.write(img, "png", out)
    return out.toByteArray()
  }

  private fun withAlpha(rgb: Int, alpha: Int) = Color((alpha shl 24) or (rgb and 0xFFFFFF), true)
}
