# RFC: EchoUI, a theme format for fully custom interfaces

## Summary

I'd like to add a theme format to EchoMusic called EchoUI. A theme is a single `.echoui` file that can restyle and rearrange the whole interface: colors, fonts, shapes, motion, and the layout of every screen, including the player, mini player and navigation. Users import a theme from Settings > Appearance > Themes and restart the app to apply it.

Themes are data only. They can't run code, so a theme from a stranger can't touch accounts, files or the network beyond what the app allows.

I've already mapped the current code on my fork, under `docs/echoui/`:

- `PLAN.md`: the full plan
- `SCHEMA-v1.md`: the draft file format for the manifest and design tokens
- `SLOTS.md`: every screen split into named regions, with file and line references
- `ACTIONS.md`: around 100 user actions with stable IDs and safety tiers
- `BINDINGS.md`: the app state themes can read

 I'm opening this issue before writing much code because the later phases touch most screens, and I'd rather agree on the approach first.

## Why

EchoMusic already has a lot of appearance options, and people clearly want more control. The Nothing style shows both the demand and the cost: it's a second design system, and supporting it takes `isNothingTheme` checks in 55 files (206 call sites). Every new look added that way makes the screens harder to maintain.

EchoUI turns that around. Screens get built from named slots with a built-in default, and a theme decides what goes in each slot. Once that's in place, new looks come from theme files, not new branches in the code. The Nothing style could eventually ship as a bundled theme and drop its special cases.

## What a theme can do

- Set every Material color role and EchoMusic-specific colors, or generate a scheme from a seed, including the current track's album colors
- Bring its own fonts and type scale, shapes, spacing, icons and motion
- Lay out each screen freely: move, restyle, hide or replace any region
- Bind buttons and gestures to app actions from a fixed list (play, skip, like, open queue, navigate, and so on)
- Provide light and dark variants and different layouts for phones, tablets and landscape

## What a theme can't do

- Run code. Layouts use a small expression language for values and conditions, with no loops and no access outside the state the app exposes.
- Read listening history or stats without declaring the `listening-data` capability. A theme that declares it can't load anything from the internet, so that data can't leak through an image URL.
- Load remote assets from hosts it didn't declare. The user approves the list of hosts on import.
- Lock a user out. A launcher shortcut always opens the built-in theme manager, and a theme that crashes the app on launch is disabled automatically with a warning.

## How it would land

The work is split so each step is useful and reviewable on its own:

1. File format, validator and CLI (`echoui validate`, `echoui pack`), plus token theming: colors, fonts, shapes, motion. The theme manager with import, switching and recovery. Behind a feature flag.
2. The layout engine (slots, components, bindings, actions), starting with the player, mini player and navigation.
3. The main screens: home, library, search, album, artist, playlists, lyrics, queue, menus.
4. Everything else, plus tablet and landscape layouts, transitions, remote assets and export.
5. Developer tooling: a Kotlin DSL, hot reload over adb, starter templates.
6. Documentation and a frozen v1 schema.

New modules: `echoui-schema` (pure Kotlin, shared by the app and the CLI), `echoui-engine` (Android), `echoui-dsl` and `echoui-cli`. It uses kotlinx.serialization, which the app already depends on. Both FOSS and GMS flavors get it.

Performance: layouts are parsed once at startup, not per frame. I'll add a macrobenchmark comparing startup and scroll jank against the built-in UI, and we can agree on a budget before anything leaves the feature flag.

## Bugs found along the way

The audit turned up a few existing issues I can send as separate small PRs, whatever you decide about EchoUI:

- `MainActivity.kt:880-881`: the Search and Library launcher shortcuts look swapped.
- `MainActivity.kt:2316` navigates to `recognition?autoStart=true`, but the nav graph only declares `recognition`.
- `HomeSection.Shortcuts` is never added to the home sections, so speed dial never shows.
- A handful of composables have no callers (`ExploreScreen`, `BigSeekBar`, `VolumeSlider`, `LyricsLineV2` and others).

## Questions for maintainers

1. Are you open to this direction, starting with step 1 behind a flag?
2. Any preferences on module names or where the schema lives?
3. Would you want the Nothing style moved to a bundled theme once the engine covers enough screens, or kept as it is?
4. Is there anything in the slot approach that conflicts with UI work you already have planned?
