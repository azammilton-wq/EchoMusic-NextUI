# EchoUI bindings: Phase 0 inventory

Status: Phase 0 draft. Bindings are the read-only app state themes use in layouts, written as `{name}`. The expression language itself is specified in Phase 2. Paths are relative to `app/src/main/kotlin/com/music/echo/`.

## Where player state lives today

Most of it is on `PlayerConnection` (`playback/PlayerConnection.kt`), reached in Compose through `LocalPlayerConnection`. Some is on `MusicService`, the cast handler (GMS flavor only) and `LanSyncManager`. A fair amount is computed inside `Player.kt` and isn't available anywhere else, such as the effective position, gradient colors and sleep timer time left.

Phase 2 adds one `PlayerUiState` that gathers all of this in one place. The engine reads that, and the built-in player can use it too, which removes the duplicate logic. For example, the current lyric line is computed separately in `Lyrics.kt:528` and `PlayerSyncedLyricsView.kt:79`.

## player

| Binding | Type | Source today |
|---|---|---|
| `player.id`, `player.title` | string | `mediaMetadata` (:147) |
| `player.artists` | list of `{id, name}` | `mediaMetadata.artists` |
| `player.album` | `{id, title}` | `mediaMetadata.album` |
| `player.artworkUrl` | url | `mediaMetadata.thumbnailUrl` |
| `player.explicit`, `player.isVideo`, `player.isEpisode`, `player.isLocal` | bool | `mediaMetadata`, Player.kt:349 |
| `player.liked`, `player.inLibrary`, `player.disliked` | bool | `currentSong` (:180), Player.kt:1727 |
| `player.isPlaying` | bool | `isEffectivelyPlaying` (:127, aware of cast and LAN) |
| `player.isBuffering` | bool | `playbackState` (:85) |
| `player.position`, `player.duration` | ms | Player.kt:581-604 (effective position) |
| `player.progress` | 0 to 1 | position / duration |
| `player.shuffle` | bool | `shuffleModeEnabled` (:215) |
| `player.repeat` | `off`, `all`, `one` | `repeatMode` (:216) |
| `player.canSkipPrevious`, `player.canSkipNext` | bool | (:218-219) |
| `player.muted`, `player.volume` | bool, 0 to 1 | `isMuted` (:228), `MusicService.playerVolume` (:685) |
| `player.speed` | number | `player.playbackParameters.speed` |
| `player.error` | string or null | `error` (:227) |
| `player.format` | `{codec, bitrate, sampleRate}` | `currentFormat` (:184) |
| `player.download` | `none`, `queued`, `downloading`, `done` | Player.kt download state |
| `player.canvas` | `{type, url}` or null | `canvasArtwork` (Player.kt:868) |
| `player.sheetProgress` | 0 to 1 | `BottomSheetState.progress` |
| `player.queueSheetProgress` | 0 to 1 | `queueSheetState` |
| `player.isFullscreen`, `player.showLyrics` | bool | Player.kt state |
| `player.sleepTimer` | `{active, endsAt, endOfSong, remainingMs}` | `MusicService.sleepTimer` (:719) |
| `player.mix` | `{on, status, bpm, next}` | `MusicService.mixOn`, `mixStatus` (:773, :793) |
| `player.cast` | `{active, device}` | cast handler (GMS only; always inactive on FOSS) |
| `player.remote` | `{active, peer}` | `LanSyncManager.isRemoteControlling` (:230) |

## album colors

| Binding | Type | Source today |
|---|---|---|
| `album.dominant`, `album.vibrant`, `album.vibrantDark`, `album.vibrantLight`, `album.muted`, `album.mutedDark`, `album.mutedLight` | color | Palette swatches, `ui/theme/PlayerColorExtractor.kt` |
| `album.gradient` | list of colors | `extractGradientColors` (PlayerColorExtractor.kt:11) |
| `album.isTopLight` | bool | Artwork top luminance, Player.kt:435 |

## queue

| Binding | Type | Source today |
|---|---|---|
| `queue.title` | string | `queueTitle` (:210) |
| `queue.items` | list of songs | `queueWindows` (:211) |
| `queue.index`, `queue.size` | int | `currentMediaItemIndex` (:212) |
| `queue.locked` | bool | `QueueEditLockKey` |
| `queue.similar` | list of songs | `MusicService.automixItems` (:925) |

## lyrics

| Binding | Type | Source today |
|---|---|---|
| `lyrics.state` | `loading`, `none`, `plain`, `synced` | `InlineLyricsView` |
| `lyrics.lines` | list of `{text, startMs, endMs, words, translation, romanized}` | `currentLyrics` (:181) |
| `lyrics.currentIndex` | int | `LyricsUtils.findCurrentLineIndex` |
| `lyrics.provider` | string | `currentLyrics.provider` |

Inside `lyrics.line` a theme also gets `line.state` (`past`, `active`, `upcoming`), `line.progress` (0 to 1) and `word.progress` for word-synced lyrics.

## items

Inside list and grid slots, `item` is the current element: `item.id`, `item.title`, `item.subtitle`, `item.artworkUrl`, `item.artists`, `item.albumId`, `item.duration`, `item.explicit`, `item.isPlaying`, `item.downloaded`, `item.index`.

## app and device

| Binding | Type |
|---|---|
| `app.route`, `app.tab` | string |
| `app.dark` | bool (from the theme mode) |
| `app.online` | bool |
| `app.version` | string |
| `device.widthClass`, `device.heightClass` | `compact`, `medium`, `expanded` |
| `device.orientation` | `portrait`, `landscape` |
| `device.reduceMotion` | bool |
| `theme.state.<key>` | Values the theme sets with `state.set` |

## listening data (needs the `listening-data` capability)

| Binding | Source today |
|---|---|
| `stats.topSongs`, `stats.topArtists`, `stats.topAlbums` | `ui/screens/StatsScreen.kt` queries |
| `stats.listenTimeMs` | same |
| `history.recent` | `ui/screens/HistoryScreen.kt` |

## Gestures today

The default theme has to reproduce these. They also show which gesture hooks the engine needs:

- Player sheet: vertical drag and fling to expand, collapse, or dismiss (`BottomSheet.kt:80-235`). Dismissing stops playback and clears the queue.
- Artwork: horizontal swipe to skip (`Thumbnail.kt:326`), double tap left, center or right third for −10 s, play/pause, +10 s (`Thumbnail.kt:613-648`).
- Title and artist: tap to navigate, long press to copy (Player.kt:1953-2095).
- Lyrics: tap a line to seek, long press to select, manual scroll pauses auto-scroll (`Lyrics.kt:1001-1046`).
- Queue: swipe to remove, drag to reorder (`Queue.kt:1276-1380`).
- Mini player: horizontal drag to skip, with sensitivity from `SwipeSensitivityKey` (`MiniPlayer.kt:483-535`).

Themes can attach `onTap`, `onDoubleTap`, `onLongPress`, `onSwipeLeft`, `onSwipeRight`, `onSwipeUp`, `onSwipeDown` and `onDrag` to any slot or component.
