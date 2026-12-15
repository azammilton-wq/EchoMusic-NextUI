package echo.music.echoui.cli

import kotlinx.serialization.json.JsonPrimitive

/** Starter themes for `echoui init`. */
object Templates {
  val names = listOf("minimal", "full")

  /** Returns file path -> content for [template]. */
  fun files(template: String, id: String, name: String): Map<String, ByteArray> =
    when (template) {
      "minimal" -> minimal(id, name)
      "full" -> full(id, name)
      else -> throw IllegalArgumentException("Unknown template $template")
    }

  private fun manifest(
    id: String,
    name: String,
    modes: List<String>,
    previews: List<String>,
    description: String,
  ): String {
    fun list(items: List<String>) = items.joinToString(", ") { q(it) }
    return """
      |{
      |  "schemaVersion": 1,
      |  "id": ${q(id)},
      |  "name": ${q(name)},
      |  "version": "1.0.0",
      |  "description": ${q(description)},
      |  "author": { "name": "Your Name" },
      |  "license": "MIT",
      |  "minAppVersion": "1.5.0",
      |  "modes": [${list(modes)}],
      |  "defaultMode": ${q(modes.first())},
      |  "preview": [${list(previews)}]
      |}
      |"""
      .trimMargin()
  }

  private fun q(s: String) = JsonPrimitive(s).toString()

  private fun minimal(id: String, name: String): Map<String, ByteArray> {
    val dark =
      """
      |{
      |  "color": {
      |    "primary": "#7C9CFF",
      |    "onPrimary": "onColor({color.primary})",
      |    "background": "#0E0F13",
      |    "onBackground": "#E6E7EC",
      |    "surface": "#15171D",
      |    "onSurface": "#E6E7EC"
      |  }
      |}
      |"""
        .trimMargin()
    return linkedMapOf(
      "manifest.json" to
        manifest(id, name, listOf("dark"), listOf("preview/player.png"), "A dark theme.")
          .encodeToByteArray(),
      "tokens/dark.json" to dark.encodeToByteArray(),
      "preview/player.png" to
        PreviewImage.render(
          top = 0x1E2233,
          bottom = 0x0E0F13,
          accent = 0x7C9CFF,
          foreground = 0xE6E7EC,
        ),
    )
  }

  private fun full(id: String, name: String): Map<String, ByteArray> {
    val base =
      """
      |{
      |  "font": {
      |    "display": { "system": "google-sans" },
      |    "body": { "system": "sans-serif" },
      |    "mono": { "system": "monospace" }
      |  },
      |  "type": {
      |    "displayLarge": { "font": "display", "size": 57, "weight": 700, "lineHeight": 64, "letterSpacing": -0.25 },
      |    "headlineMedium": { "font": "display", "size": 28, "weight": "semiBold", "lineHeight": 36 },
      |    "titleLarge": { "font": "display", "size": 22, "weight": "medium" },
      |    "bodyLarge": { "font": "body", "size": 16, "lineHeight": 24 },
      |    "bodyMedium": { "font": "body", "size": 14, "lineHeight": 20 },
      |    "labelLarge": { "font": "body", "size": 14, "weight": "medium", "letterSpacing": 0.1 },
      |    "echo.playerTitle": { "font": "display", "size": 26, "weight": 700, "transform": "none" },
      |    "echo.playerArtist": { "font": "body", "size": 16, "weight": 400 },
      |    "echo.lyricActive": { "font": "display", "size": 28, "weight": 700, "lineHeight": 36 },
      |    "echo.timer": { "font": "mono", "size": 12, "letterSpacing": 0.5 }
      |  },
      |  "shape": {
      |    "extraSmall": { "corner": 6 },
      |    "small": { "corner": 10 },
      |    "medium": { "corner": 18, "style": "squircle" },
      |    "large": { "corner": 26, "style": "squircle" },
      |    "extraLarge": { "corner": 32, "style": "squircle" },
      |    "echo.artwork": { "corners": [28, 28, 12, 12], "style": "squircle" },
      |    "echo.miniPlayer": { "corner": "50%" },
      |    "echo.navBar": { "corner": 24, "style": "cut" }
      |  },
      |  "space": { "xs": 4, "sm": 8, "md": 16, "lg": 24, "xl": 32, "screenPadding": "{space.lg}" },
      |  "size": { "miniPlayerHeight": 72, "navBarHeight": 80, "artworkMax": 360, "iconButton": 48 },
      |  "border": { "card": { "width": 1, "color": "{color.outlineVariant}" } },
      |  "elevation": { "card": 0, "sheet": 6, "miniPlayer": 8 },
      |  "motion": {
      |    "duration": { "fast": 150, "medium": 300, "slow": 500 },
      |    "easing": {
      |      "standard": "cubic-bezier(0.2, 0, 0, 1)",
      |      "emphasized": "cubic-bezier(0.3, 0, 0, 1)",
      |      "bouncy": { "spring": { "damping": 0.6, "stiffness": 400 } }
      |    },
      |    "transition": {
      |      "screenEnter": { "type": "slide+fade", "from": "end", "duration": "{motion.duration.medium}", "easing": "{motion.easing.standard}" },
      |      "screenExit": { "type": "fade", "duration": "{motion.duration.fast}", "easing": "{motion.easing.standard}" },
      |      "sheetOpen": { "type": "slide", "from": "bottom", "duration": "{motion.duration.slow}", "easing": "{motion.easing.emphasized}" },
      |      "playerExpand": { "type": "spring", "easing": "{motion.easing.bouncy}" }
      |    },
      |    "reduceMotion": "respect"
      |  },
      |  "effect": {
      |    "glass": {
      |      "default": {
      |        "tint": "{color.echo.glassTint}",
      |        "opacity": 0.6,
      |        "blur": 24,
      |        "vibrancy": 1.2,
      |        "lensHeight": 16,
      |        "lensAmount": 0.4,
      |        "chromaticAberration": false,
      |        "depth": true
      |      }
      |    },
      |    "blur": { "playerBackground": 60 },
      |    "gradient": {
      |      "playerBackground": { "type": "linear", "angle": 180, "colors": "{album.gradient}" },
      |      "header": { "type": "radial", "colors": ["{color.primaryContainer}", "{color.background}"] }
      |    }
      |  }
      |}
      |"""
        .trimMargin()

    val dark =
      """
      |{
      |  "color": {
      |    "generate": { "seed": "{album.vibrant}", "style": "tonalSpot", "contrast": 0.0 },
      |    "primary": "#9DB2FF",
      |    "onPrimary": "onColor({color.primary})",
      |    "primaryContainer": "darken({color.primary}, 0.55)",
      |    "background": "#0E0F13",
      |    "onBackground": "#E6E7EC",
      |    "surface": "#13151A",
      |    "onSurface": "#E6E7EC",
      |    "surfaceContainer": "lighten({color.surface}, 0.04)",
      |    "surfaceContainerHigh": "lighten({color.surface}, 0.08)",
      |    "outlineVariant": "alpha({color.onSurface}, 0.16)",
      |    "echo": {
      |      "playerBackground": "mix({album.mutedDark}, #000000, 0.4)",
      |      "seekActive": "{album.vibrantLight}",
      |      "seekInactive": "alpha({color.onSurface}, 0.2)",
      |      "lyricActive": "#FFFFFF",
      |      "lyricInactive": "alpha(#FFFFFF, 0.35)",
      |      "navBar": "{color.surfaceContainer}",
      |      "miniPlayer": "{color.surfaceContainerHigh}",
      |      "glassTint": "alpha(#FFFFFF, 0.08)"
      |    }
      |  }
      |}
      |"""
        .trimMargin()

    val light =
      """
      |{
      |  "color": {
      |    "generate": { "seed": "{album.vibrant}", "style": "tonalSpot", "contrast": 0.0 },
      |    "primary": "#3A57C9",
      |    "onPrimary": "onColor({color.primary})",
      |    "primaryContainer": "lighten({color.primary}, 0.6)",
      |    "background": "#FAFAFD",
      |    "onBackground": "#1A1B20",
      |    "surface": "#FFFFFF",
      |    "onSurface": "#1A1B20",
      |    "surfaceContainer": "darken({color.surface}, 0.04)",
      |    "surfaceContainerHigh": "darken({color.surface}, 0.08)",
      |    "outlineVariant": "alpha({color.onSurface}, 0.12)",
      |    "echo": {
      |      "playerBackground": "mix({album.mutedLight}, #FFFFFF, 0.5)",
      |      "seekActive": "{album.vibrantDark}",
      |      "seekInactive": "alpha({color.onSurface}, 0.2)",
      |      "lyricActive": "#111111",
      |      "lyricInactive": "alpha(#111111, 0.35)",
      |      "navBar": "{color.surfaceContainer}",
      |      "miniPlayer": "{color.surfaceContainerHigh}",
      |      "glassTint": "alpha(#000000, 0.05)"
      |    }
      |  }
      |}
      |"""
        .trimMargin()

    return linkedMapOf(
      "manifest.json" to
        manifest(
            id,
            name,
            listOf("dark", "light"),
            listOf("preview/player-dark.png", "preview/player-light.png"),
            "Light and dark theme that follows the album art.",
          )
          .encodeToByteArray(),
      "tokens/base.json" to base.encodeToByteArray(),
      "tokens/dark.json" to dark.encodeToByteArray(),
      "tokens/light.json" to light.encodeToByteArray(),
      "preview/player-dark.png" to
        PreviewImage.render(
          top = 0x26304F,
          bottom = 0x0E0F13,
          accent = 0x9DB2FF,
          foreground = 0xE6E7EC,
        ),
      "preview/player-light.png" to
        PreviewImage.render(
          top = 0xDCE3FF,
          bottom = 0xFAFAFD,
          accent = 0x3A57C9,
          foreground = 0x1A1B20,
        ),
    )
  }
}
