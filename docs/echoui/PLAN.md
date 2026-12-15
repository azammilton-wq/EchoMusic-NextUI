# EchoUI theme SDK: design and phased plan

Status: Phase 0 in progress. Nothing is built yet.

## Goal

Let users redesign EchoMusic's interface without forking the app. A theme author writes a theme with the EchoUI SDK, either by hand or with an AI agent, and packs it into one file such as `xyz.echoui`. The user imports it from Settings > Appearance > Themes > Load custom UI (or opens the file from any app), confirms, and the app restarts with the new interface.

A theme controls how the app looks and how it is laid out. EchoMusic still owns playback, downloads, lyrics fetching, accounts and data. A theme can change where every control sits, what it looks like, how it animates and what gesture triggers it, but it can never run its own code.

## Decisions so far

| Topic | Decision |
|---|---|
| Who writes themes | Developers by hand, or AI agents working for them |
| Authoring format | JSON/YAML, plus a Kotlin DSL that compiles to the same JSON |
| Depth of control | Restyle every component and rearrange layouts freely (options A and B) |
| Navigation | Full freedom: add, remove and reorder tabs, any nav style |
| Player screen | Full layout freedom |
| Motion | Themes control animations and transitions |
| Icons | Themes can ship their own icon packs |
| Built-in effects | Glass, blur, album colors and wavy sliders are available as building blocks |
| Screen sizes | Themes can define layouts per size class and orientation |
| Existing appearance settings | Locked and disabled while a custom theme is active |
| Light and dark | A theme can ship one or both |
| Album colors | Fully available to themes |
| Screens off limits | None, with one safety rule (see "Recovery path") |
| File size | No fixed cap (see "Large files") |
| Metadata | Required: name, author, version, description, license, screenshots |
| Installed themes | Several installed, switch freely |
| Export | Users can export an installed theme back to `.echoui` |
| Open from other apps | Yes: file managers, WhatsApp, Telegram and so on |
| Broken theme | Show a warning, disable the theme, return to the built-in UI |
| Old themes on new app versions | Work partly: unknown or missing parts fall back to the default |
| Remote assets | Allowed (see "Remote assets") |
| Actions | Themes can trigger every app action through a registry (no scripting) |
| Gestures | Themes map gestures to actions |
| Flavors | Both FOSS and GMS |
| Upstream | Planned for submission to EchoMusicApp |
| Team | Two people plus AI subagents |

## How it works

### The `.echoui` file

A zip archive with a fixed layout:

```
xyz.echoui
├── manifest.json        name, id, author, version, license, schemaVersion, minAppVersion
├── tokens/              colors, typography, shapes, spacing, elevation, motion
│   ├── light.json
│   └── dark.json
├── layouts/             one file per screen or slot, with size-class variants
│   ├── player.json
│   ├── player.expanded.json
│   ├── miniplayer.json
│   ├── navigation.json
│   └── home.json
├── components/          reusable components the theme defines itself
├── actions.json         gesture and button to action bindings
├── assets/              fonts, images, vector icons, Lottie files
│   └── icons/
└── preview/             screenshots for the theme picker
```

`schemaVersion` lets the app read old themes after the format grows. `minAppVersion` lets the app warn when a theme needs a newer EchoMusic.

### The rendering engine

Android can't safely load compiled Compose code from a file, so the app reads the theme's data and builds the interface from it at runtime. The engine has five parts.

1. Slots. Every screen is split into named slots (`player.artwork`, `player.controls`, `nav.bar`, `home.section.quickPicks` and so on). A theme can replace a slot, restyle it, move it or hide it. A slot the theme doesn't mention renders the built-in version, which is also how old themes keep working after an update.
2. Components. Two kinds. Primitives (box, row, column, stack, lazy list and grid, text, image, icon, button, slider, spacer) let a theme build anything. Smart components wrap the existing EchoMusic pieces (seek bar, synced lyrics, queue, artwork, song row, glass surface, wavy slider) so a theme can reuse them with its own styling.
3. Bindings. A small expression language connects layouts to app state, for example `{player.title}`, `{player.progress}`, `{player.albumColors.vibrant}` or `{queue.size > 0}`. It supports values, simple math and conditions, with no loops and no access outside the exposed state.
4. Actions. A registry gives every user-facing app action a stable ID: `player.play`, `player.seek(to)`, `queue.add(song)`, `nav.open(route)`, `library.like(song)`, `sheet.open(menu)` and so on. Buttons and gestures (tap, long press, swipe, drag, double tap) point at these IDs. This is how "full control over all actions" works without letting a theme run code.
5. Theme host. Loads the active theme once at app start, validates it, builds the layout trees and supplies them to the screens. This is why a theme change needs a restart.

### Theme manager

Lives under Settings > Appearance > Themes:

- List of installed themes with preview images and metadata
- Load custom UI (file picker) and an intent filter so `.echoui` files open EchoMusic directly
- Import flow: validate, show metadata, warnings and remote domains, then confirm and prompt for a restart
- Switch, export, delete, and "Use built-in UI"
- While a custom theme is active, the current appearance settings are locked with a note saying which theme controls them

Themes are copied into app-private storage on import, so the original file can be deleted.

### Failure handling

- At import: schema validation, asset checks, version checks. Errors block the import. Problems that only affect some slots become warnings.
- At startup: if the app crashes before the theme finishes loading two launches in a row, the next launch disables the theme, starts with the built-in UI and shows a warning naming the theme and the error.
- At runtime: a slot that fails to build falls back to its built-in version and the error is logged for the theme author.

### Recovery path

Themes can restyle every screen, including settings. The theme manager itself stays reachable whatever a theme does: a launcher shortcut (long press the app icon) always opens the built-in theme manager, and the first launch after applying a theme shows a "Revert to built-in UI" notification. Without this, a broken or hostile theme could trap a user.

### Large files

There's no fixed size limit. The importer still checks the compression ratio and file count to reject zip bombs, rejects paths that escape the archive, and shows the size before install. Large assets load lazily.

### Remote assets

Themes can reference HTTPS images, fonts and animations. Because a remote URL tells that server when someone opens the app, the import screen lists every remote domain and asks the user to allow it. Remote assets download once, stay cached for offline use, and fall back to the default if they fail. Plain HTTP is rejected.

### Performance

Layout trees are parsed and built once at startup, not on every frame. We'll add a macrobenchmark comparing startup time and scroll jank of the built-in UI against a heavy test theme, and agree on a budget before upstream submission.

## SDK tooling

The CLI and the schema are written in Kotlin/JVM. The app already parses JSON with kotlinx.serialization, so the schema module, the validator and the Kotlin DSL can be one shared library used by the app and the CLI. That way a theme that passes `echoui validate` loads in the app. The CLI ships as a runnable JAR first; a native binary can come later if needed.

Planned commands:

| Command | What it does |
|---|---|
| `echoui init` | Starts a theme from a template |
| `echoui validate` | Checks schema, bindings, action IDs and assets |
| `echoui pack` | Builds the `.echoui` file |
| `echoui preview` | Pushes the theme to a connected phone over adb and hot reloads it |
| `echoui unpack` | Extracts an `.echoui` for editing |

Power users get a developer mode in the app that watches a folder and reloads the theme without restarting.

## Module layout

| Module | Role |
|---|---|
| `echoui-schema` | Pure Kotlin. Data model, serialization, validation, schema versioning |
| `echoui-dsl` | Kotlin DSL that produces schema objects |
| `echoui-cli` | The command-line tool |
| `echoui-engine` | Android. Slot system, component and action registries, bindings, asset loading, theme host |
| `app` | Screens refactored into slots, theme manager UI, import and recovery flows |

## Phased plan

Each phase ends with something that works on a real device.

### Phase 0: groundwork

Progress: the slot map, action list, bindings list and schema draft are done (`SLOTS.md`, `ACTIONS.md`, `BINDINGS.md`, `SCHEMA-v1.md`). The RFC is drafted in `RFC.md` and ready to post.

- Open an RFC issue upstream at EchoMusicApp with this plan, before writing much code. The refactor touches most screens, so maintainers need to agree early.
- Inventory every screen and composable that becomes a slot, and every user action that goes into the action registry.
- Draft `schemaVersion` 1 for the manifest and tokens.

Result: agreed spec, slot map, action list.

### Phase 1: file format and tokens

- `echoui-schema` with manifest and token models, validation and versioning
- CLI with `init`, `validate`, `pack`, `unpack`
- Theme host that loads tokens at startup: colors, typography, shapes, spacing, motion, light and dark variants, album color bindings
- Theme manager: import from settings and from other apps, multiple themes, switch, delete, restart prompt, settings lock
- Failure handling and the recovery entry point

Result: the first real `.echoui` file that recolors and restyles the whole app.

### Phase 2: engine core and the player

- Component primitives, bindings and the action registry
- Gesture mapping
- Slot system with built-in fallbacks
- Convert the player, mini player and navigation (including custom tabs) to slots

Result: themes can fully redesign the parts of the app people see most.

### Phase 3: main screens

- Home, library, search, album, artist and playlist screens
- Lyrics, queue, menus and bottom sheets
- Custom icon packs

Subagents can convert screens in parallel here, once phase 2 has fixed the patterns.

Result: almost the whole app is themeable.

### Phase 4: everything else

- Settings and the remaining screens
- Size-class and orientation layouts (tablet, landscape, foldables)
- Screen transitions and shared element motion
- Remote assets with the domain approval prompt and cache
- Theme export

Result: no part of the UI is out of a theme's reach.

### Phase 5: power-user tooling

- Kotlin DSL
- `echoui preview` with adb hot reload and the in-app developer mode
- Starter templates: a full copy of the built-in UI as a theme, plus two or three example themes
- Performance benchmark and budget

Result: a comfortable workflow for writing themes by hand.

### Phase 6: AI guidance and upstream

- A skill and guide that teaches AI agents the schema, slots, bindings and actions, with worked examples, so an agent can produce a valid theme from a description
- Full SDK documentation
- Freeze `schemaVersion` 1
- Split the work into reviewable PRs for upstream, behind a feature flag until it's stable

Result: a stable SDK, documented for people and AI agents, submitted upstream.

## Resolved questions

1. Recovery path: a launcher shortcut (long press the app icon) always opens the built-in theme manager. During the first launch after a theme is applied, a notification also offers "Revert to built-in UI".
2. Listening data: themes get history, play counts and stats only by declaring the `listening-data` capability, and a theme that declares it can't load remote assets. The validator enforces this, so the data never leaves the phone. See `SCHEMA-v1.md`.
3. Upstream: we send the work upstream in reviewable pieces. Anything upstream doesn't accept stays in this fork.
