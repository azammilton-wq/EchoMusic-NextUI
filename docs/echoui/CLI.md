# echoui command-line tool

`echoui` creates, checks and packs EchoUI themes. It uses the same `echoui-schema` library as the app's importer, so a theme that passes `echoui validate` loads in the app.

## Build and run

The tool is a Kotlin/JVM program in the `echoui-cli` module. It needs Java 21.

```sh
./gradlew :echoui-cli:fatJar
java -jar echoui-cli/build/libs/echoui.jar --help
```

`echoui.jar` holds every dependency, so it can be copied anywhere. A shell alias saves typing:

```sh
alias echoui="java -jar $PWD/echoui-cli/build/libs/echoui.jar"
```

`./gradlew :echoui-cli:installDist` also works: it writes a launcher script to `echoui-cli/build/install/echoui/bin/echoui`.

The examples below assume the alias.

## Commands

| Command | What it does |
|---|---|
| `echoui init <dir>` | Creates a theme source folder from a template |
| `echoui validate <dir \| file.echoui>` | Checks a theme and lists every problem |
| `echoui pack <dir>` | Validates, then builds a `.echoui` file |
| `echoui unpack <file.echoui> <dir>` | Extracts a `.echoui` file for editing |

`echoui --help` lists the commands, `echoui <command> --help` shows one command's options, and `echoui --version` prints the tool and schema version.

Options can go before or after the arguments, and take their value as `--name value` or `--name=value`.

### init

```sh
echoui init my-theme
echoui init my-theme --template full --id dev.example.mytheme --name "My Theme"
```

| Option | Meaning |
|---|---|
| `--template minimal` | Default. Dark mode only, a few colors, one preview image |
| `--template full` | Light and dark modes, `tokens/base.json` with shared tokens, and every token section in [SCHEMA-v1.md](SCHEMA-v1.md): generated and direct colors, `color.echo` roles, color functions, album colors, system fonts, type styles, shapes, space, size, border, elevation, motion (durations, easings, transitions) and effects (glass, blur, gradient) |
| `--id <id>` | Theme id, reverse-domain style. Default `dev.example.<folder name>` |
| `--name <name>` | Display name, 1 to 40 characters. Default: the folder name in title case |

The target folder must be empty or not exist. Preview images are generated placeholders; replace them with real screenshots before sharing the theme.

### validate

```sh
echoui validate my-theme
echoui validate neon-1.0.0.echoui
echoui validate my-theme --json
echoui validate my-theme --app-version 1.4.12
```

Problems are grouped by file, errors before warnings, then a summary line:

```
manifest.json
  error   author.name: Required
tokens/dark.yaml
  error   color.background: Reference {color.nope} doesn't point at any token
  warning color.primary: Empty value. In YAML a value starting with # is a comment, so quote colors: "#FF2D95"

Invalid: 2 errors, 1 warning
```

A clean theme prints one line:

```
Valid: Neon (dev.echomusic.neon 1.0.0), 0 errors, 0 warnings
```

| Option | Meaning |
|---|---|
| `--json` | Print a JSON report instead (see below) |
| `--app-version <version>` | Warn when the manifest's `minAppVersion` is newer than this |

A folder is read the way `pack` will see it: YAML files stand in for their JSON names, and hidden files and OS clutter are skipped. A `.echoui` file is extracted to a temporary folder and checked exactly as the app reads it, with no YAML conversion. An archive that won't open (not a zip, a path that leaves the archive, a zip bomb) is reported as an error on the archive itself.

### pack

```sh
echoui pack my-theme
echoui pack my-theme -o dist/my-theme.echoui
echoui pack my-theme -o dist/my-theme.echoui --force
```

`pack` validates first and refuses to pack a theme with errors (warnings are fine and are printed). Then it builds the archive:

- `.yaml` and `.yml` files are stored as `.json`, so the app only reads JSON
- hidden files and folders (any name starting with `.`, such as `.DS_Store` or `.git/`) and OS clutter (`Thumbs.db`, `desktop.ini`, `__MACOSX/`) are left out
- entries are sorted and carry a fixed timestamp, so the same input always gives a byte-identical file

| Option | Meaning |
|---|---|
| `-o`, `--output <file>` | Where to write. Default `<id>-<version>.echoui` in the current folder |
| `--force` | Overwrite the output file if it exists |

### unpack

```sh
echoui unpack neon-1.0.0.echoui neon
```

The target folder must be empty or not exist. Extraction applies the same safety checks as the app: no absolute paths or `..`, a limit on the number of files, and a check on the compression ratio.

## YAML

Any theme file may be written in YAML instead of JSON: `tokens/dark.yaml` is read as `tokens/dark.json`. Having both `x.json` and `x.yaml` (or `x.yaml` and `x.yml`) is an error. Problems are reported against the YAML file you edit.

YAML is read with the YAML 1.2 core schema, so `yes` and `no` stay text. Colors start with `#`, which begins a comment in YAML, so quote them:

```yaml
color:
  primary: "#FF2D95"
  onPrimary: "onColor({color.primary})"
```

An unquoted color reads as an empty value; `validate` warns about every empty value. Duplicate keys are an error.

## Exit codes

| Code | Meaning |
|---|---|
| 0 | Success. Warnings may have been printed |
| 1 | The theme has validation errors (or the archive was rejected); nothing was packed |
| 2 | Usage error (unknown command or option, missing argument) or IO error (missing file, non-empty target folder, output exists without `--force`) |

## JSON report

`echoui validate --json` prints one JSON object on stdout and nothing else, for scripts and automated tools. The shape is stable:

```json
{
  "ok": false,
  "manifest": { "id": "dev.echomusic.neon", "name": "Neon", "version": "1.0.0" },
  "errors": [
    { "file": "tokens/dark.yaml", "path": "color.background", "message": "Reference {color.nope} doesn't point at any token" }
  ],
  "warnings": [
    { "file": "manifest.json", "path": "minAppVersion", "message": "Made for EchoMusic 1.5.0 or newer; some parts may use the built-in look" }
  ]
}
```

| Field | Meaning |
|---|---|
| `ok` | `true` when there are no errors and the manifest was read. Matches exit code 0 |
| `manifest` | `id`, `name` and `version` from the manifest, or `null` when the manifest is missing or has errors |
| `errors`, `warnings` | Lists of issues, possibly empty |
| `file` | Path inside the theme, as the author wrote it (`tokens/dark.yaml`, not the converted name). For an archive that won't open, the archive's file name |
| `path` | Dotted location inside the file (`color.echo.seekActive`, `font.display.files[0].src`), or `""` for the whole file |
| `message` | Plain-language explanation |

Issues are ordered by file (`manifest.json` first, then `tokens/`, then the rest) and within a file by severity and position. A fix loop for a script or agent: run `validate --json`, fix each error at `file` and `path`, repeat until `ok` is `true`, then `pack`.

## Example theme

[examples/neon/](examples/neon/) is a complete source folder: a high-contrast dark neon theme with album colors, a custom `echo.playerTitle` style, squircle shapes and spring motion. Its `tokens/dark.yaml` is written in YAML; the other files are JSON.

```sh
echoui validate docs/echoui/examples/neon
echoui pack docs/echoui/examples/neon
```
