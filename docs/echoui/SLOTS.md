# EchoUI slot map: Phase 0 inventory

Status: Phase 0 draft. A slot is a named region a theme can restyle, move, hide or replace. Each slot has a built-in default, so a theme only mentions the slots it changes. Paths are relative to `app/src/main/kotlin/com/music/echo/`, line numbers from commit `f6cc3941`.

## Naming

- `screen.region` for screen regions: `album.header`, `home.section.hero`
- `screen.region.part` for parts inside a region: `album.header.title`
- Shared components have no screen prefix: `item.song`, `sheet.menu`, `dialog.prompt`
- Restyling a shared component changes it everywhere. A theme can override it for one screen with `album.trackList > item.song`.

## How navigation works today

Routes are strings registered in `ui/screens/NavigationBuilder.kt:77-720`. Only the tabs are typed, through the `Screens` sealed class (`ui/screens/Screens.kt:9-66`). The bottom bar shows Home, Podcasts, Search and Library; Listen Together sits in the top bar by default (`ListenTogetherInTopBarKey`). Tab order is fixed, and `DefaultOpenTabKey` only picks the start tab.

There are four nav bar implementations: `FloatingNavigationToolbar` (default), `AppFloatingNavBar` (`UseFloatingNavBarKey`), plus `AppNavigationBar` and `AppNavigationRail`, which are currently unused (the rail is disabled with a hardcoded `showRail = false` at `MainActivity.kt:938`). Each has Nothing and Liquid Glass branches.

Themes get full control over tabs, so the engine replaces this with one theme-driven tab model. A theme lists its tabs, each pointing at a built-in screen or a theme-defined screen, and the nav bar slot draws them.

## App shell

| Slot | Today |
|---|---|
| `app.topBar` | `MainActivity.kt:1373-1536`, shown on home, podcasts, library and Listen Together |
| `app.topBar.title` | `MainActivity.kt:1216` |
| `app.topBar.actions` | History, Stats, Listen Together, profile ring |
| `app.navBar` | One of the four implementations above |
| `app.navBar.overflowSheet` | `ui/component/FloatingNavigationToolbar.kt:441` ("More options": Music Flow, AI, Recognition, Shuffle, Wrapped) |
| `app.miniPlayer` | See the player section |
| `app.snackbar` | `MainActivity.kt:1372` |

Shell visibility rules (`MainActivity.kt:921-935`, `:1569-1578`) become per-screen properties a theme can change.

## Player, mini player, queue and lyrics

The full player is a custom bottom sheet (`ui/component/BottomSheet.kt:51`) whose `progress` (0 to 1) drives the mini player fade and the player reveal. The queue is a second sheet nested inside it. The engine exposes `progress` as `{player.sheetProgress}`, so a theme can animate anything between mini and full player.

Today the player picks between many hardcoded variants: new and old designs (`UseNewPlayerDesignKey`), seven background styles (`PlayerBackgroundStyle`), three slider styles, three button styles, plus Nothing and Liquid Glass branches. Each of these becomes a theme choice, and the built-in defaults reproduce the current look.

### Full player

`ui/player/Player.kt` (`BottomSheetPlayer` at :307). Portrait layout starts at :3870, landscape at :3792. Themes can define both.

| Slot | Today |
|---|---|
| `player.background` | Per `PlayerBackgroundStyle`: blur :1268, gradient :1294, glow :1320, Apple-style full-bleed cover :1481, live mesh and liquid glass :1574, default :1704 |
| `player.topPills` | Song, Video, Music Flow tabs (:1801) and the best-part pill (:1830) |
| `player.artwork.header` | "Playing from" (`Thumbnail.kt:413`) |
| `player.artwork` | Swipeable artwork pager (`Thumbnail.kt:259`), rotating disc and canvas video options |
| `player.artwork.seekOverlay` | `Thumbnail.kt:960` |
| `player.error` | `PlaybackError.kt:31` |
| `player.lyrics.inline` | Full lyrics in place of the artwork (:3972) |
| `player.lyrics.preview` | One current line under the artwork (`PlayerSyncedLyricsView.kt:55`) |
| `player.info.title` | (:1931) |
| `player.info.artists` | With explicit badge (:2009-2100) |
| `player.info.castLabel` | "Casting to ..." (:1993) |
| `player.actions` | Download, lyrics menu, dislike, like with heart burst (:2104; old design :2342) |
| `player.seekbar` | Default, wavy, squiggly, slim, Nothing dotted (:2525-2658) |
| `player.time.position`, `player.time.duration` | (~:2752, :3069) |
| `player.badges` | Codec and bitrate, LAN, bit-perfect, mix status, sleep timer (~:2770-3060) |
| `player.mix.nextLine` | (:2517) |
| `player.controls.transport` | Previous, ±10 s, play/pause, next (:3141; old design :3439, Apple-style :3505) |
| `player.controls.episode` | Podcast skip and speed (`EpisodeControls.kt:20`) |
| `player.volume` | (:3585) |
| `player.outputDevice` | (:3722, old design) |
| `player.queueHandle` | Queue sheet's collapsed row (`Queue.kt:336`) |

### Mini player

`ui/player/MiniPlayer.kt:187` chooses between three variants. Themes replace all three with one `app.miniPlayer` slot.

| Slot | Today |
|---|---|
| `mini.background` | `MiniPlayer.kt:1261` (blur, gradient, glow, mesh, glass) |
| `mini.artwork` | Circular art with progress ring (:640) |
| `mini.info` | Title, artists, cast name, error text (:713) |
| `mini.controls` | Previous, play/pause, next (:1409) |
| `mini.progress` | Ring (:668) or line (:962) |
| `navBar.miniPlayer` | Player docked in the floating nav bar (`FloatingMiniPlayer.kt:85`) |

### Queue

`ui/player/Queue.kt:169`

| Slot | Today |
|---|---|
| `queue.handle` | Queue, sleep timer, lyrics, comments, shuffle, repeat buttons (:336; old design :520) |
| `queue.nowPlaying` | Now-playing card with like, lock and more (:796-924) |
| `queue.modes` | Shuffle, repeat, start radio (:938-1080) |
| `queue.header` | Queue title and clear button (:1102-1170) |
| `queue.list` | Reorderable, swipe to remove (:1269-1436) |
| `queue.similar` | Automix suggestions (:1450) |

### Lyrics

`ui/component/Lyrics.kt:192`

| Slot | Today |
|---|---|
| `lyrics.translationBanner` | (:732-815) |
| `lyrics.lines` | (:896-1035) |
| `lyrics.line` | Each line, drawn with one of ten `LyricsAnimationStyle` values (`MetroLyrics.kt:442`) |
| `lyrics.resumeScroll` | (:1046) |
| `lyrics.selectionBar`, `lyrics.shareCard` | (:1095, :1419) |
| `lyrics.loading`, `lyrics.notFound` | `InlineLyricsView` in Player.kt |

`lyrics.line` gets the current line, word timings and line state (past, active, upcoming) as bindings, so a theme can define its own lyric animation. The existing ten styles stay available as presets.

### Player menu

`ui/menu/PlayerMenu.kt:116`: `menu.player.actionGrid` (:441) and `menu.player.group` (:505, :724). The speed and tempo dialogs are `dialog.speed` and `dialog.tempoPitch`.

## Home

`ui/screens/HomeScreen.kt`

| Slot | Today |
|---|---|
| `home.chips` | ChipsRow with "Surprise me" (:851) |
| `home.pullRefresh` | |
| `home.loading` | Shimmer (:1629) |
| `home.section.hero` | HeroCarousel (:1015), `ShowHomeHeroCarouselKey` |
| `home.section.shortcuts` | Speed dial tiles (:930), `ShowSpeedDialKey` |
| `home.section.madeForYou` | Taste playlists and daily discover (:971) |
| `home.section.accountPlaylists` | (:1224) |
| `home.section.community` | (:1188), `ShowHomeCommunityKey` |
| `home.section.forgottenFavorites` | (:1281) |
| `home.section.similar` | "Similar to..." (:1379) |
| `home.section.yt` | YouTube Music sections such as Listen again and Quick picks (:1423, :1500, :1575) |
| `home.section.moodGenres` | (:1591), `ShowHomeMoodAndGenresKey` |
| `home.podcast` | Podcast chip page: `ui/component/PodcastHome.kt:41` |

Section order today (`:762-793`): hero, the first three YouTube Music sections, the personal sections (shuffled with `RandomizeHomeOrderKey`), then the remaining YouTube Music sections. Themes can set their own order and pick which sections show.

## Library

| Slot | Today |
|---|---|
| `library.filterChips` | `ui/screens/library/LibraryScreen.kt:147` |
| `library.sourceTabs` | In-app vs Spotify (:508) |
| `library.fab`, `library.fabSheet` | (:293, :310) |
| `library.mix.sortHeader`, `.autoPlaylists`, `.items` | `LibraryMixScreen.kt:257, :314, :288` |
| `library.songs.chips`, `.sortHeader`, `.list` | `LibrarySongsScreen.kt:170-351` |
| `library.albums.*`, `library.artists.*`, `library.playlists.*` | chips, sortHeader, list or grid, empty |
| `library.podcasts.*` | `LibraryPodcastsScreen.kt:50-78` |
| `library.spotify.profileHeader`, `.likedSongsCard`, `.grid` | `LibrarySpotifyScreen.kt` |
| `localSongs.searchBar`, `.controlsCard`, `.list`, `.scanSheet` | `LocalSongScreen.kt:405-1022` |

## Search

| Slot | Today |
|---|---|
| `search.bar` | `ui/screens/search/SearchScreen.kt:300-430` |
| `search.discover.chartsCard`, `.categoryCard` | (:492, :573) |
| `search.suggest.history`, `.suggestions` | `OnlineSearchScreen.kt:143-232` |
| `search.local.chips`, `.results` | `LocalSearchScreen.kt` |
| `searchResult.chips`, `.section`, `.empty`, `.loading` | `OnlineSearchResult.kt:289-426` |

## Album

`ui/screens/AlbumScreen.kt`

| Slot | Today |
|---|---|
| `album.topBar` | (:868), includes selection mode |
| `album.backdrop` | Blurred art, canvas video, gradient (:252-288) |
| `album.artwork` | (:301) |
| `album.title`, `album.artistChip`, `album.meta` | (:361) |
| `album.actions` | (:~546) |
| `album.description` | (:650) |
| `album.trackList` | (:698-714) |
| `album.otherVersions`, `album.releasesForYou` | (:772, :814) |

## Artist

`ui/screens/artist/ArtistScreen.kt`

| Slot | Today |
|---|---|
| `artist.hero` | Photo or video with scrim (:271-340) |
| `artist.name`, `artist.stats`, `artist.about` | (:146-246) |
| `artist.actions` | Subscribe, Radio, Shuffle, Play (:592-802) |
| `artist.localSongs`, `artist.localAlbums` | (:821, :896) |
| `artist.section` | (:947-1020) |
| `artist.fab`, `artist.topBar` | (:1102, :1227) |
| `artistSongs.*`, `artistAlbums.*`, `artistItems.*` | sub-screens |

## Playlists

| Slot | Today |
|---|---|
| `playlist.header` | `OnlinePlaylistScreen.kt:649`, and the header in each other playlist screen |
| `playlist.actions` | Save, play, share, download, shuffle, more (:695-1172) |
| `playlist.trackList` | (:367) |
| `playlist.related` | (:450) |
| `playlist.topBar` | (:520), with search on local and auto playlists |
| `playlist.local.editOverlay` | `LocalPlaylistScreen.kt:893` |

Online, local, Spotify, auto, cache, top and bottom playlists share these slots. A theme can target one kind with `playlist[kind=local]`.

## Other screens

| Screen | Slots |
|---|---|
| Explore | not routed today (`ExploreScreen.kt` is unused) |
| Charts | `charts.countrySelector`, `.topSongs`, `.section` |
| Mood and genres | `moodGenres.groupTitle`, `.grid` |
| New releases, browse | `browse.title`, `.grid` |
| History | `history.searchField`, `.chips`, `.dateTitle`, `.list`, `.fab` |
| Stats | `stats.periodChips`, `.wrappedBanner`, `.mostPlayedSongs`, `.mostPlayedArtists`, `.mostPlayedAlbums`, `.activitySheet` |
| Wrapped | `wrapped.storyProgress`, `.storyHeader`, `.slide`, `.shareCard` |
| Podcasts | `podcasts.yourPodcasts`, `.continueListening`, `.newEpisodes`, `.explore` |
| Account | `account.chips`, `.grid` |
| Login | `login.topBar` only. The web view stays as it is. |
| Equalizer | `eq.topBar`, `.simpleMode`, `.presets`, `.bands`, `.autoEqSheet` |
| Recognition | `recognition.state.ready`, `.listening`, `.processing`, `.success`, `.noMatch`, `.error` |
| Music Flow | `musicFlow.page`, `.page.lyrics`, `.page.metadata`, `.page.actions` |
| Ambient | `ambient.background`, `.artwork`, `.title`, `.lyrics` |
| Listen Together | `together.roomStatus`, `.users`, `.joinRequests`, `.suggestions`, `.joinCreate`, `.chat.messages`, `.chat.input` |
| Generate | `generate.headerCard`, `.insights` |

## Settings

Every settings page is a top bar plus a column of settings groups. Themes style them through the shared components below, plus:

| Slot | Today |
|---|---|
| `settings.title`, `settings.search`, `settings.categoryChips` | `ui/screens/settings/SettingsScreen.kt:414-474` |
| `settings.group.<name>` | (:~615-680) |
| `settings.<page>.topBar`, `settings.<page>.group.<name>` | each sub-page |

A theme can't hide or move the Appearance > Themes entry, and `nav.themes` always opens the built-in theme manager. That's the recovery path from `PLAN.md`.

## Shared components

| Slot | Today |
|---|---|
| `item.song`, `item.song.grid` | `ui/component/Items.kt:420, :501` |
| `item.album`, `item.artist`, `item.playlist` (+ `.grid`) | Items.kt:567-896 |
| `item.yt`, `item.yt.grid` | Items.kt:1058, :1187 |
| `item.thumbnail`, `item.playingIndicator`, `item.swipe` | Items.kt:1396, `PlayingIndicator.kt`, Items.kt:1719 |
| `item.shortcut`, `item.autoPlaylist`, `item.moodGenre`, `item.discoverCategory` | home and library tiles |
| `section.title` | `NavigationTitle.kt:36` |
| `chips.row` | `ChipsRow.kt:64, :172` |
| `list.sortHeader`, `list.scrollbar` | `SortHeader.kt:48`, `DraggableScrollBarOverlay.kt` |
| `state.empty`, `state.loading` | `EmptyPlaceholder.kt:21`, `shimmer/` |
| `fab` | `HideOnScrollFAB.kt:34` |
| `text.expandable` | `ExpandableText.kt` |
| `sheet.base`, `sheet.menu`, `sheet.page` | `BottomSheet.kt:51`, `BottomSheetMenu.kt:62`, `BottomSheetPage.kt` |
| `menu.group`, `menu.actionGrid`, `menu.item` | `Menu.kt:25`, `NewMenuComponents.kt` |
| `menu.song`, `menu.album`, `menu.artist`, `menu.playlist`, `menu.queue`, `menu.lyrics` | `ui/menu/*Menu.kt` |
| `dialog.default`, `dialog.prompt`, `dialog.list`, `dialog.textField`, `dialog.enum` | `Dialog.kt:57-242`, `EnumDialog.kt` |
| `pref.entry`, `pref.switch`, `pref.slider`, `pref.groupTitle`, `settings.group` | `Preference.kt:45-334`, `Material3SettingsGroup.kt:40` |
| `search.bar` | `SearchBar.kt:64` |

## App-wide overlays

| Slot | Today |
|---|---|
| `overlay.menuSheet`, `overlay.pageSheet` | `MainActivity.kt:1961, :1966` |
| `overlay.audioDevice` | `echomusic/AudioDeviceBottomSheet.kt` |
| `dialog.profile` | `SettingDialoge.kt:59` |
| `dialog.welcome`, `dialog.update`, `dialog.whatsNew` | `MainActivity.kt:2091, :783, :791` |
| `dialog.lanPair`, `dialog.sharedSong`, `dialog.ringtone` | `MainActivity.kt:1978, :2033, :2055` |
| `overlay.commentSheet` | `CommentSheet.kt` |

## Where this meets the existing code

The Nothing style already does a small version of this: `NothingComponents.kt` holds alternate components, and screens branch on `MaterialTheme.isNothingTheme`, pure black and the Liquid Glass config. Slots would replace those branches. The Nothing style can become a bundled theme once enough slots exist, which removes the branches instead of adding more.

## Issues found during the audit

Unrelated to EchoUI, worth fixing or cleaning up separately:

1. `HomeSection.Shortcuts` is never added to the home section list, so speed dial never renders, even though `ShowSpeedDialKey` is read.
2. Several composables are never used: `ExploreScreen`, `SuggestionsTabContent`, `MusicFlowEntryCard`, `SpeedDialGridItem`, `RandomizeGridItem`, `NavigationTile`, `IntegrationCard`, `GridMenu`, `AppearancePreviewCard`, `BackgroundVideoView` (Player.kt:4124), `BigSeekBar`, `VolumeSlider`, `FavoriteButton` (MiniPlayer.kt:1165), `LyricsLineV2`, `echomusicLyricsLine`.
