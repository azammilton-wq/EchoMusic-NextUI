# EchoUI format, schema version 1: manifest and tokens

Status: Phase 0 draft. Layouts, components, bindings and actions get their own spec in Phase 2; this file covers what Phase 1 needs.

## Archive layout

An `.echoui` file is a zip archive. Paths are case sensitive and use `/`.

```
manifest.json            required
tokens/light.json        required if "light" is in manifest.modes
tokens/dark.json         required if "dark" is in manifest.modes
tokens/base.json         optional, merged under both modes
layouts/                 Phase 2
components/              Phase 2
actions.json             Phase 2
assets/                  fonts, images, icons, animations
preview/                 screenshots for the theme picker
```

Files may be JSON or YAML (`.json`, `.yaml`, `.yml`). `echoui pack` converts YAML to JSON, so the app only ever reads JSON.

## manifest.json

```json
{
  "schemaVersion": 1,
  "id": "dev.ashfaq.neon",
  "name": "Neon",
  "version": "1.0.0",
  "description": "High contrast neon look with a vinyl player.",
  "author": { "name": "ashfaqizop", "url": "https://github.com/ashfaqizop" },
  "license": "MIT",
  "minAppVersion": "1.5.0",
  "modes": ["dark", "light"],
  "defaultMode": "dark",
  "preview": ["preview/player.png", "preview/home.png"],
  "remoteDomains": ["cdn.example.com"],
  "capabilities": []
}
```

| Field | Required | Rules |
|---|---|---|
| `schemaVersion` | yes | Integer. The app refuses versions newer than it knows and reads older ones through migrations. |
| `id` | yes | Reverse-domain style, `[a-z0-9_.]`, 3 to 100 characters. Importing a theme with an installed `id` is treated as an update. |
| `name` | yes | 1 to 40 characters. |
| `version` | yes | Semantic version. |
| `description` | no | Up to 300 characters. |
| `author.name` | yes | Up to 60 characters. |
| `author.url` | no | HTTPS URL, shown but never opened without a tap. |
| `license` | yes | SPDX identifier, or `"proprietary"`. |
| `minAppVersion` | yes | EchoMusic version name. Older apps show a warning and load what they understand. |
| `modes` | yes | `["light"]`, `["dark"]` or both. With one mode the app ignores the system dark setting. |
| `defaultMode` | no | Which mode to use when the system setting can't decide. Defaults to the first entry in `modes`. |
| `preview` | yes | 1 to 8 images inside `preview/`. |
| `remoteDomains` | no | Every host the theme loads remote assets from. The validator rejects remote URLs on hosts not listed here. The import screen shows this list for approval. |
| `capabilities` | no | Opt-in access to sensitive data. See below. |

### Capabilities

Most state (track title, artwork, progress, queue) is open to every theme. Listening data is sensitive, so a theme has to ask for it:

| Capability | Gives access to |
|---|---|
| `listening-data` | History, play counts, top artists and songs, stats and wrapped data |

A theme that requests `listening-data` may not use remote assets. The validator rejects a manifest with both, so listening data can never leave the phone through an image URL.

## Tokens

Token files define the design system. Every field is optional: anything left out uses the built-in value. `base.json` is merged first, then the mode file on top.

### References and values

Any value can point at another token or at live app state:

| Form | Example | Meaning |
|---|---|---|
| Literal | `"#ED5564"`, `16`, `"bold"` | A fixed value |
| Token reference | `"{color.primary}"` | Another token in this theme |
| Album color | `"{album.vibrant}"` | A color pulled from the current track's artwork |
| Function | `"alpha({color.primary}, 0.6)"` | One of a small set of color functions |

Album colors: `album.dominant`, `album.vibrant`, `album.vibrantDark`, `album.vibrantLight`, `album.muted`, `album.mutedDark`, `album.mutedLight`, plus `album.gradient` (a list). Each has a fallback to `color.primary` when no artwork is loaded.

Color functions: `alpha(c, a)`, `lighten(c, amount)`, `darken(c, amount)`, `mix(c1, c2, ratio)`, `onColor(c)` (black or white, whichever reads better on `c`).

Circular references are a validation error.

### color

Colors are `#RRGGBB` or `#AARRGGBB`. A theme can set roles directly, generate them from a seed, or both (direct roles win over generated ones):

```json
{
  "color": {
    "generate": { "seed": "{album.vibrant}", "style": "tonalSpot", "contrast": 0.0 },
    "primary": "#FF2D95",
    "background": "#000000",
    "echo": {
      "playerBackground": "{album.mutedDark}",
      "seekActive": "{color.primary}",
      "seekInactive": "alpha({color.onSurface}, 0.2)",
      "lyricActive": "#FFFFFF",
      "lyricInactive": "alpha(#FFFFFF, 0.35)",
      "navBar": "{color.surfaceContainer}",
      "miniPlayer": "{color.surfaceContainerHigh}",
      "glassTint": "alpha(#FFFFFF, 0.08)"
    }
  }
}
```

`generate.style` takes the palette styles the app already uses through materialkolor: `tonalSpot`, `neutral`, `vibrant`, `expressive`, `rainbow`, `fruitSalad`, `monochrome`, `content`, `fidelity`. A seed of `{album.*}` regenerates the scheme when the track changes, the same way album art recoloring works today.

Material roles: every Material 3 `ColorScheme` role by its Compose name (`primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`, `secondary` through `tertiary` and their variants, `background`, `onBackground`, `surface`, `onSurface`, `surfaceVariant`, `onSurfaceVariant`, `surfaceTint`, `inverseSurface`, `inverseOnSurface`, `inversePrimary`, `error` set, `outline`, `outlineVariant`, `scrim`, `surfaceBright`, `surfaceDim`, `surfaceContainerLowest` through `surfaceContainerHighest`).

EchoMusic roles live under `color.echo`. The list above is the starting set; the Phase 0 slot audit will add the rest.

### font and type

Fonts are files inside `assets/fonts/`, or remote HTTPS URLs on a declared domain. Variable fonts can set axes.

```json
{
  "font": {
    "display": { "files": [{ "src": "assets/fonts/Monument.otf", "weight": 800 }] },
    "body": {
      "files": [{ "src": "assets/fonts/Inter.ttf", "axes": { "wght": 400, "wdth": 100 } }]
    },
    "mono": { "system": "monospace" }
  },
  "type": {
    "displayLarge": { "font": "display", "size": 57, "weight": 800, "lineHeight": 64, "letterSpacing": -0.5 },
    "bodyMedium": { "font": "body", "size": 14 },
    "echo.playerTitle": { "font": "display", "size": 28, "weight": 800, "transform": "uppercase" },
    "echo.lyricActive": { "font": "display", "size": 30, "weight": 700 },
    "echo.timer": { "font": "mono", "size": 12 }
  }
}
```

`system` takes `default`, `serif`, `sans-serif`, `monospace`, `cursive`, or one of the bundled families (`google-sans`, `sans-flex`, `outfit`, `plus-jakarta-sans`, `dot-gothic`).

Type styles: the 15 Material 3 styles (`displayLarge` through `labelSmall`) plus `echo.*` styles. Sizes are in sp, letter spacing in sp. `transform` takes `none`, `uppercase`, `lowercase`, `capitalize`.

### shape

```json
{
  "shape": {
    "extraSmall": { "corner": 8 },
    "medium": { "corner": 20, "style": "squircle" },
    "echo.artwork": { "corners": [32, 32, 8, 8] },
    "echo.miniPlayer": { "corner": "50%" },
    "echo.navBar": { "corner": 28, "style": "cut" }
  }
}
```

`corner` is dp or a percentage. `corners` sets top-start, top-end, bottom-end, bottom-start. `style` is `rounded` (default), `cut`, or `squircle`. Named shapes cover the five Material sizes plus `echo.*` shapes for the artwork, cards, sheets, mini player, nav bar, buttons and chips.

### space, size, border, elevation

```json
{
  "space": { "xs": 4, "sm": 8, "md": 16, "lg": 24, "xl": 32, "screenPadding": 20 },
  "size": { "miniPlayerHeight": 72, "navBarHeight": 80, "artworkMax": 360, "iconButton": 48 },
  "border": { "card": { "width": 1, "color": "{color.outlineVariant}" } },
  "elevation": { "card": 0, "sheet": 6, "miniPlayer": 8 }
}
```

All in dp. A theme can add its own names here and use them from layouts later.

### motion

```json
{
  "motion": {
    "duration": { "fast": 150, "medium": 300, "slow": 500 },
    "easing": {
      "standard": "cubic-bezier(0.2, 0, 0, 1)",
      "bouncy": { "spring": { "damping": 0.6, "stiffness": 400 } }
    },
    "transition": {
      "screenEnter": { "type": "slide+fade", "from": "end", "duration": "{motion.duration.medium}", "easing": "{motion.easing.standard}" },
      "playerExpand": { "type": "spring", "easing": "{motion.easing.bouncy}" }
    },
    "reduceMotion": "respect"
  }
}
```

`reduceMotion` is `respect` (default: follow the system "remove animations" setting) or `ignore`. Transition types for Phase 1 are `none`, `fade`, `slide`, `slide+fade`, `scale`, `scale+fade` and `spring`. Shared element transitions come in Phase 4.

### effect

Presets for the effects the app already has, so layouts can refer to them by name:

```json
{
  "effect": {
    "glass": {
      "default": {
        "tint": "{color.echo.glassTint}", "opacity": 0.6, "blur": 24, "vibrancy": 1.2,
        "lensHeight": 16, "lensAmount": 0.4, "chromaticAberration": false, "depth": true
      }
    },
    "blur": { "playerBackground": 60 },
    "gradient": {
      "playerBackground": { "type": "linear", "angle": 180, "colors": ["{album.vibrantDark}", "#000000"] }
    }
  }
}
```

Glass parameters match the existing Liquid Glass settings. Gradient types are `linear`, `radial` and `sweep`; `colors` may be `"{album.gradient}"`.

## Settings locked while a theme is active

These appearance settings are disabled with a "Controlled by <theme name>" note:

- Dark mode, pure black, pure black mini player
- Theme color, album art recoloring, monochrome, Nothing style
- App font and custom font
- Slider style, squiggly slider, hide player slider
- Thumbnail corner radius
- Player button style, player background style, mini player background style
- Lyrics animation style
- Every Liquid Glass setting
- Transition settings

The final list comes from the Phase 0 slot audit. Behavior settings (playback, lyrics provider, haptics, and so on) stay with the user.

## Validation

`echoui validate` and the in-app importer run the same checks:

1. The archive opens, no path leaves the archive, the compression ratio and entry count are within the zip-bomb limits.
2. `manifest.json` exists and matches this spec.
3. Token files for every declared mode exist and parse.
4. Every reference resolves and none is circular.
5. Every local asset exists; every remote URL is HTTPS on a declared domain.
6. `listening-data` and remote assets are not both present.

Unknown fields produce warnings, not errors, so a newer theme can still load on an older app.
