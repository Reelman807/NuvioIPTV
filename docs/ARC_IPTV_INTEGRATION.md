# Nuvio Arc IPTV integration

This is an experimental integration branch, not an installable release.

## Source references

- Arc base: ysosrs123/NuvioTV-Fork, commit 5a207a7961fcb445f067a8489f896b333146e23b.
- IPTV donor: homelessbrian/NuvioPlusIPTV, commit 29b32cc16d801f38aa75a8cb9743775a3208df1e.
- Both projects use GPL-3.0; preserve their licenses and attributions. Imported files retain upstream content.

## Approach

Keep Arc's navigation, theme, Scout, media library, and playback pipeline. Integrate the donor's user-supplied IPTV and sports features in dependency order. Do not replace Arc's application or Gradle file with the donor's wholesale. Keep main unchanged until the integration is tested.

The experimental application ID is com.nuvio.tv.arciptv (debug suffix .debug). The upstream automatic updater is disabled until custom releases exist. No playlist credentials, signing keys, or service secrets belong in this public repository.

## Initial source changes

- Stalker and Live TV model types, M3U parsing and catch-up URL logic.
- Sports preview restoration state and upstream unit tests.
- Basic M3U parser smoke tests using example.com URLs.
- Separate application ID and update configuration.

## Remaining integration

1. EPG: XMLTV, language normalization, guide event titles, placeholder matching, database and guide caches.
2. Playlist sources: provider clients, preferences, repository, network dependencies, profile isolation, scheduling, and settings screens.
3. Sports: event models, league catalog, feed providers, channel matching, standings, favourite teams, game panels, channel selection and multiview. Use only channels the viewer is authorized to access.
4. Playback: integrate IPTV-specific controller, catch-up and recording functions; reconcile native dependencies and Arc's existing video/audio functionality.
5. UI: adapt MainActivity, sidebar and navigation, routes, translations and theme tokens. Preserve Arc's original Home, Scout, Calendar and library screens.
6. Build: establish clean CI, run unit tests, validate app manifest/provider authorities and ARM64 APK output. Test on Shield with a user-authorized playlist.
7. Publish a separately signed APK only after successful checks.

## Acceptance gates

- No overwriting existing Arc or original Nuvio installs.
- No regression in Arc's existing movies, shows, Scout, remote focus and playback.
- Add and refresh M3U/Xtream playlists, show channel groups, EPG, favourites, and play authorized streams.
- Sports hub lists live/upcoming events, follows teams/leagues and matches games to channels; validate game stats and multiview.
- Full debug build and tests pass; test on actual Android TV before a release.

Compilation and runtime behavior have not yet been verified. The legacy nuvio-livetv.patch is a starting point only and does not capture the latest sports functionality.
