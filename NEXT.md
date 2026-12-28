# What's next

Where things stand, and the steps for everything still to do. Tick things off as they get done, and
delete this file when it's empty.

## Where things stand

- Version **0.9.4** is out, on the website and on GitHub Releases.
- On `main`, tested but **not released** (it could go out as 0.9.5):
  - Full screen lyrics on phone and PC, one break for music notes, bigger window buttons
  - PC: full screen doesn't minimize itself when another app gets the focus
  - PC: double-clicking the title bar doesn't shrink the page's title
  - Carbonara-Sync 2.0, which also follows lyrics whose times drift off and back
  - Liquid glass: popups are blurred until only the colours behind them are left
- **Device sync, audio outputs and the TV app are not started.** There's no code for them yet, only the
  plan below.

## House rules

- 0.9.x is for polish. The next big one is 1.0.0, and after that new things go to `experimental`.
- Don't release or bump the version until asked. A push to `main` always builds and tests, and publishes
  only if `appVersion` in `app/build.gradle.kts` isn't on the website yet. A release also needs
  `release-notes/v<version>.md`.
- Glow belongs in the lyrics and nowhere else.
- Don't change the Better Together (Cool Integrations) protocol: its names, keys and actions stay.
- The PC version compiles the phone's own source. A new file in `app/src/main/java` that talks to Android
  itself goes in `androidOnly` in `desktop/build.gradle.kts`, with a file of the same name in
  `desktop/src/main/kotlin`.
- No copyrighted songs or lyrics in the repo, and nothing trained on them in the app.

## 1. Device sync

What was asked for:

- A sync toggle in both apps that runs a simple web server.
- Devices are paired. One device can have several IPs and still has to count as the same device.
- It syncs statistics, playlists, settings and the current song.
- Audio outputs, Bluetooth included. Cast comes later, as an optional extra.

### 1a. Playlists (they don't exist yet)

- [ ] Store playlists: an id made once (a UUID), a name, songs in order, when it last changed, and a mark
      for deleted ones so a deletion syncs too.
- [ ] Library: a Playlists section next to Songs, Albums and Artists, with a page for each playlist.
- [ ] "Add to playlist" in a song's menu (`SongMenu` in `music/MusicUi.kt`); make, rename, reorder, delete.

### 1b. Things that have to be the same on every device

- [ ] **Songs.** Ids don't match between devices: the phone uses MediaStore's, the PC a hash of the file's
      path. Match by title, artist and length instead (album to break ties), and keep entries for songs
      this device doesn't have rather than dropping them.
- [ ] **Statistics** (`stats/ListeningStats.kt`, `listening.db`). Move the database to version 2: give
      every play a UUID, the device it's from and when it last changed (`ListeningRecorder` rewrites the
      same row every 30 seconds while a song plays). Merging is then "take plays I don't have, or newer
      copies". Old rows get an id once, in `onUpgrade`. Resetting the statistics has to sync as well, or
      they come straight back.
- [ ] **Settings** (`settings/AppSettings.kt`). Note when each one changed; the newest wins. Leave out what
      only means something on one device: `lyricsFolder` at least, and the PC's music folders, window and
      volume, which are kept elsewhere already.
- [ ] **Current song.** The song, position, playing or paused, the queue, shuffle and repeat, and which
      device it's playing on.

### 1c. Server and pairing

- [ ] Every device makes itself a permanent id and key the first time, and is known by those. Its IPs are
      only a list of places to try, updated every time it's seen.
- [ ] Pairing: one device shows a short code, the other types it in. After that every request is signed.
      Anything from a device that isn't paired is refused, except the pairing itself, which is only open
      while the code is showing and allows only a few tries.
- [ ] A small HTTP server on a plain `ServerSocket`, shared by both apps. Android doesn't have
      `com.sun.net.httpserver`, and the PC's installer would need another Java module for it.
- [ ] Finding each other: mDNS (`NsdManager` on Android) with typing an address as the way out. Try all
      known IPs at once and use the first that answers with the right id.
- [ ] Android: `PlaybackService` only runs while there's music, so decide when the server runs with the app
      closed. Check whether targeting API 37 needs the local network permission.
- [ ] PC: Windows asks about the firewall the first time the app listens. Say so next to the toggle.
- [ ] Off by default. Off means no server and nothing sent.

### 1d. Screens

- [ ] A Sync page in Settings (`SettingsPage` in `settings/SettingsScreen.kt`): the toggle, this device's
      name, pairing, paired devices with when each last synced, and what to sync.
- [ ] In the player: what's playing on another device, and carrying on with it here.

### 1e. Audio outputs

- [ ] A button in the player that lists outputs and switches between them.
- [ ] Android: outputs from `AudioManager.getDevices`, switched with ExoPlayer's `setPreferredAudioDevice`,
      or the system's own output switcher. Check Bluetooth headphones on a real phone.
- [ ] PC: list outputs with `AudioSystem.getMixerInfo()`. `PcSound` opens one speaker (`RealSpeaker`) and
      keeps it, so it has to learn to open another one mid-song without losing its place.
- [ ] Bluetooth: devices already paired with the phone or PC show up as outputs. Pairing new ones stays in
      the system's settings.
- [ ] Later, optional: Cast.

### 1f. Tests

- [ ] Two devices in one test, on both apps' tests: pairing, a wrong code, an unpaired device refused, the
      same device on a new IP, merging both ways, the same sync twice changing nothing, deletions.
- [ ] Phone and PC on the same Wi-Fi, for real.

## 2. Android TV app (Chromecast 4K with Google TV)

What was asked for: it works only as a sync device, with only a now playing screen. Its statistics are
sent to the others but never shown in the app. It needs 1b and 1c first.

- [ ] Decide first: does the TV play the sound itself, streaming the song from the paired device, or only
      show what's playing elsewhere? Sending its own statistics suggests it plays.
- [ ] A new `:tv` module (`settings.gradle.kts`): a leanback launcher entry, a banner, no touchscreen
      needed. Share the player, cover and lyrics code instead of copying it.
- [ ] First start: show the pairing code. After that, only now playing: cover, title, progress, lyrics,
      and the remote's play, pause, next and back buttons.
- [ ] If it plays: the paired device's server has to serve song files, with ranges so seeking works.
- [ ] Release workflow: build and sign the TV app too, and decide how it updates.

## 3. Loose ends

- [ ] Full screen lyrics on a real phone: rotation and the system bars were never checked on one.
- [ ] The blurrier glass popups on a real phone. They were only looked at in the PC version. The strength is
      `PopupBlur` in `ui/glass/GlassComponents.kt`.
- [ ] Carbonara-Sync is still weak on some songs whose .lrc times are far off. `drift()` in
      `lyrics/VoiceFit.kt` is the part that deals with those.
      `training/README.md` has how to score a change, and how to teach the net again.
