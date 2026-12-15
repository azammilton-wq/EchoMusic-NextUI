# EchoUI action registry: Phase 0 inventory

Status: Phase 0 draft. These are the action IDs themes can bind to buttons and gestures. The "Today" column points at the current implementation (paths relative to `app/src/main/kotlin/com/music/echo/`; `playback-mod/` means `playback/src/main/kotlin/echo/music/iad1tya/playback/`). Line numbers are from commit `f6cc3941` and will drift.

## How themes call actions

In layouts and `actions.json`, an action is an ID plus arguments:

```json
{ "onTap": { "action": "player.playPause" } }
{ "onSwipeLeft": { "action": "player.next" } }
{ "onTap": { "action": "nav.album", "args": { "id": "{item.albumId}" } } }
{ "onLongPress": [ { "action": "system.haptic", "args": { "type": "LONG_PRESS" } }, { "action": "song.menu", "args": { "id": "{item.id}" } } ] }
```

A list runs in order. Arguments can use bindings. An unknown ID is a validation warning, and the control does nothing at runtime, so old themes keep working when IDs change.

## Safety tiers

Every action has a tier. The tier decides what the engine does when a theme triggers it. Themes get the full list, but they can't get around these rules.

| Tier | Examples | Rule |
|---|---|---|
| Normal | play, skip, like, navigate, open sheets | Runs directly |
| Destructive (D) | delete a playlist, clear the queue, remove downloads | Always shows the app's own confirm dialog, which the theme can restyle but not skip |
| Sensitive (S) | log out, open an external URL, share, Listen Together, remote sync | Runs only from a direct user gesture (tap, long press, swipe), never from a timer or on screen load. `system.openUrl` also shows the target host before opening. |
| Internal | login flow, backup restore, account tokens | Not exposed. Themes can navigate to the screen; the user does the rest there. |

## Registry

### player

| ID | Args | Today | Tier |
|---|---|---|---|
| `player.playPause` | | `playback/PlayerConnection.kt:411` | |
| `player.play`, `player.pause` | | PlayerConnection.kt:430, :448 | |
| `player.next` | | PlayerConnection.kt:478 | |
| `player.previous` | | PlayerConnection.kt:503 (restart or previous) | |
| `player.previousItem` | | PlayerConnection.kt:563 | |
| `player.seek` | `positionMs` | PlayerConnection.kt:463 | |
| `player.seekBy` | `deltaMs` | new, built on `player.seek` | |
| `player.restart` | | `ui/player/MiniPlayer.kt:1067` | |
| `player.shuffle.toggle` | | `ui/player/Queue.kt:439` | |
| `player.repeat.cycle` | | core `PlayerExt.kt:21` | |
| `player.mute.toggle`, `player.mute.set` | `muted` | PlayerConnection.kt:395, :399 | |
| `player.like.toggle` | | PlayerConnection.kt:387 | S (syncs to YouTube Music) |
| `player.dislike.toggle` | | `ui/player/Player.kt:1725` | |
| `player.expand`, `player.collapse` | | `MainActivity.kt:1000` (`LocalExpandPlayer`) | |
| `player.menu` | | MainActivity.kt:1007 | |
| `player.ambientMode` | | `ui/menu/PlayerMenu.kt:655` | |
| `player.songDna` | | PlayerMenu.kt:~593 | |
| `player.details` | `id` | `ui/utils/ShowMediaInfo.kt` | |
| `player.mix.start`, `player.mix.set` | `on`, `pickBest` | `playback/MusicService.kt:800`, :826 | |
| `player.episode.skipBack`, `player.episode.skipForward` | | `ui/player/EpisodeControls.kt` | |

### queue

| ID | Args | Today | Tier |
|---|---|---|---|
| `queue.open` | | MainActivity.kt:1003 | |
| `queue.play` | `source`, `startIndex` | PlayerConnection.kt:301 | |
| `queue.playShuffled` | `items` | `ui/menu/AlbumMenu.kt:328` | |
| `queue.playNext` | `items` | PlayerConnection.kt:332 | |
| `queue.add` | `items` | PlayerConnection.kt:348 | |
| `queue.jumpTo` | `index` | Queue.kt:1408 | |
| `queue.move` | `from`, `to` | Queue.kt:733 | |
| `queue.remove` | `index` | Queue.kt:1290 | D |
| `queue.clear` | | PlayerConnection.kt:362 | D |
| `queue.lock.toggle` | | Queue.kt:292 | |
| `queue.radio.start` | | PlayerConnection.kt:313 | |
| `queue.radio.from` | `songId` or `playlistId` or `artistId` | `ui/menu/SongMenu.kt:387`, `PlaylistMenu.kt:448`, `YouTubeArtistMenu.kt:101` | |

### library

| ID | Args | Today | Tier |
|---|---|---|---|
| `library.song.like` | `id` | SongMenu.kt:343 | S |
| `library.song.save` | `id` | SongMenu.kt:579 | S |
| `library.album.like` | `id` | AlbumMenu.kt:257 | |
| `library.artist.subscribe` | `id` | `ui/menu/ArtistMenu.kt:247` | S |
| `library.playlist.like` | `id` | PlaylistMenu.kt:308 | |
| `library.song.hideFromHome` | `id` | SongMenu.kt:607 | |
| `library.song.excludeFromRecs` | `id` | SongMenu.kt:640 | |
| `library.speedDial.pin` | `item` | SongMenu.kt:527 | |
| `library.song.edit` | `id` | SongMenu.kt:472 | |
| `library.song.refetch` | `id` | SongMenu.kt:969 | |
| `library.history.remove` | `eventId` | SongMenu.kt:677 | D |
| `library.cache.remove` | `id` | SongMenu.kt:725 | D |
| `library.sync` | | `utils/SyncUtils.kt:223` | S |
| `library.localScan` | | `LocalSongsViewModel.kt:38` | |
| `library.ringtone.set` | `id` | SongMenu.kt:895 | S |

### playlist

| ID | Args | Today | Tier |
|---|---|---|---|
| `playlist.addTo` | `items` | `ui/menu/AddToPlaylistDialog.kt` | |
| `playlist.create` | | `ui/component/CreatePlaylistDialog.kt:60` | |
| `playlist.rename` | `id` | PlaylistMenu.kt:203 | |
| `playlist.pin` | `id` | PlaylistMenu.kt:527 | |
| `playlist.removeSong` | `playlistId`, `songId` | SongMenu.kt:694 | D |
| `playlist.delete` | `id` | PlaylistMenu.kt:280 | D, S |
| `playlist.syncToYtm` | `id` | PlaylistMenu.kt:721 | S |
| `playlist.exportCsv` | `id` | `ui/menu/PlaylistScreenMenus.kt:113` | |
| `playlist.generateAi`, `playlist.modifyAi` | `id` | PlaylistScreenMenus.kt:95 | S |

### download

| ID | Args | Today | Tier |
|---|---|---|---|
| `download.add` | `ids` | SongMenu.kt:793 | |
| `download.remove` | `ids` | SongMenu.kt:751 | D |
| `download.export` | `ids` | SongMenu.kt:851 | |

### share

| ID | Args | Today | Tier |
|---|---|---|---|
| `share.song`, `share.album`, `share.playlist`, `share.artist` | `id` | SongMenu.kt:413, AlbumMenu.kt:355, PlaylistMenu.kt:403, ArtistMenu.kt:202 | S |
| `share.lyrics` | `lines` | `ui/component/Lyrics.kt:1175` | |

### navigation

Routes are strings passed to `navController.navigate`, defined in `ui/screens/NavigationBuilder.kt`. The engine wraps them so themes use stable IDs and never build route strings themselves.

| ID | Args | Route |
|---|---|---|
| `nav.tab` | `tab`: `home`, `podcasts`, `search`, `library`, `listenTogether`, `generate`, or a theme-defined tab | `ui/screens/Screens.kt` |
| `nav.back`, `nav.home` | | `navigateUp()`, `backToMain()` |
| `nav.album` | `id` | `album/{id}` |
| `nav.artist` | `id`, `section?` (`songs`, `albums`) | `artist/{id}`, `artist/{id}/songs`, `artist/{id}/albums` |
| `nav.playlist` | `id`, `kind` (`online`, `local`, `spotify`, `auto`, `cache`, `top`) | `utils/PlaylistNavigation.kt:26` |
| `nav.browse` | `id`, `params?` | `browse/{id}`, `youtube_browse/{id}` |
| `nav.screen` | `name`: `history`, `stats`, `wrapped`, `musicFlow`, `charts`, `moodAndGenres`, `newReleases`, `localSongs`, `account`, `recognition`, `recognitionHistory`, `ambient` | the matching route |
| `nav.settings` | `section?`, `highlightKey?` | `settings/...` |
| `nav.themes` | | Built-in theme manager. Always works, whatever the theme does. |

### search and recognition

| ID | Args | Today |
|---|---|---|
| `search.open` | | route `search_input` |
| `search.query` | `query` | route `search/{query}` |
| `search.voice` | | `ui/screens/search/SearchScreen.kt:145` |
| `recognize.start` | | `ui/screens/recognition/RecognitionScreen.kt:130` |

### lyrics

| ID | Args | Today |
|---|---|---|
| `lyrics.toggle` | | PlayerMenu.kt:672 |
| `lyrics.seekToLine` | `timeMs` | Lyrics.kt:1003 |
| `lyrics.search`, `lyrics.refetch`, `lyrics.edit` | | `ui/menu/LyricsMenu.kt:193`, :390, :375 |
| `lyrics.translate` | | LyricsMenu.kt:417 |
| `lyrics.offset` | `ms` | LyricsMenu.kt:455 |
| `lyrics.romanize.toggle` | | LyricsMenu.kt:488 |

### audio and sleep timer

| ID | Args | Today |
|---|---|---|
| `sleep.start` | `minutes` (or `endOfSong: true`) | `playback-mod/SleepTimer.kt:29` |
| `sleep.cancel` | | SleepTimer.kt:69 |
| `audio.speed` | `speed?` (no args opens the dialog) | PlayerMenu.kt:2265 |
| `audio.tempoPitch` | | PlayerMenu.kt:1025 |
| `audio.equalizer` | | route `equalizer` |
| `audio.output` | | MainActivity.kt:1011 |

### connect and social

| ID | Args | Today | Tier |
|---|---|---|---|
| `connect.open` | | PlayerMenu.kt:~607 (Echo Connect sheet) | |
| `together.open` | | route `listen_together` | |
| `together.resync` | | `listentogether/ListenTogetherManager.kt:1576` | |
| `together.chat` | | route `listen_together/chat` | S |

Room management (create, join, kick, block, host transfer), LAN pairing and cast controls stay inside their own sheets. Themes open the sheet and can restyle it but don't call these directly.

### menus and sheets

| ID | Args | Today |
|---|---|---|
| `song.menu` | `id` | `ui/menu/SongMenu.kt` through `LocalMenuState` |
| `album.menu`, `artist.menu`, `playlist.menu` | `id` | `ui/menu/*Menu.kt` |
| `queue.menu`, `lyrics.menu` | | `ui/menu/QueueMenu.kt`, `LyricsMenu.kt` |
| `sheet.open` | `id` of a theme-defined sheet | new |
| `sheet.close` | | new |

### system and theme-local state

| ID | Args | Notes | Tier |
|---|---|---|---|
| `system.haptic` | `type`: `CLICK`, `LONG_PRESS`, `SCROLL_EDGE`, `SLIDER_TICK` | `utils/HapticHelper.kt:61` | |
| `system.toast` | `text` | | |
| `system.openUrl` | `url` | Shows the host first | S |
| `state.set`, `state.toggle` | `key`, `value` | New. Variables a theme keeps for its own UI, such as which panel is open. Not persisted across restarts unless declared. | |

## Not exposed to themes

Login and logout, account tokens, backup and restore, clearing history or search history, clearing all downloads, synced content removal, equalizer profile deletion, Listen Together room moderation, LAN pairing codes. Themes can navigate to the screens where these live.

## Issues found during the audit

Two existing bugs turned up. They're unrelated to EchoUI and should be fixed separately:

1. `MainActivity.kt:880-881`: the shortcut action `ACTION_SEARCH` opens the Library tab and `ACTION_LIBRARY` opens Search. They look swapped.
2. `MainActivity.kt:2316` navigates to `recognition?autoStart=true`, but `NavigationBuilder.kt:662` only declares `recognition`, so that route may not match.
