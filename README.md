# Slink Arena

Slink Arena is an offline, single-player, Snake.io-type game for Android. You steer a snake around one big circular arena with 40 bot snakes, eating glowing pellets to grow longer and thicker. Its unique mechanic is **size-based biting** — if your head touches a snake the same size as you or smaller, you bite it off from that point to its tail; that tail becomes valuable pellets and the front part lives on, shorter. If your head touches a bigger snake, you die completely. Touching the glowing border wall also kills you. A run is endless until you die, and your score is your length.

Built natively for Android in **Kotlin with libGDX** (OpenGL 2D). Min Android 10 (API 29). Fully playable with no internet; internet is only used to check for updates.

## Workflow (trunk-based)

- **One protected long-lived branch: `main`** — always buildable, always releasable. There is **no beta branch**.
- One GitHub issue per feature/stage; a short-lived `feat/...` / `fix/...` branch per issue; PR into `main` with green CI required; squash merge; branch deleted.
- **Beta is a release channel, not a branch:** a beta is a signed APK built from a commit on `main`, published as a GitHub **pre-release** tagged `vX.Y.Z-beta.N` and delivered through the in-app updater's Beta channel. A phone-test pass promotes the *same build* to stable `vX.Y.Z`.
- Strict semver; tags = releases; Conventional Commits.
- CI: PRs/pushes run the `core` unit tests + `assembleDebug`. Tag pushes build the signed release APK + a SHA-256 checksum and publish both to the GitHub Release.

## Project layout

- `core/` — pure Kotlin game logic (no Android, no rendering): tuning config, snake trail/tube math, and (in later stages) the simulation, bite rules, bot AI and save snapshots. Unit-tested on the JVM.
- `android/` — everything device-facing: libGDX rendering, native screens, file logger, crash handler, and the in-app auto-updater (GitHub Releases, Stable/Beta channels, in-app download, SHA-256 verify, installer intent).

## Day-1 integrations

- **File logger** → `slink-arena.log` in the app's external files dir, size-based rotation.
- **Crash handler** → full crash report file on crash; a crash screen with restart/view options on the next launch.
- **Auto-updater** → checks this repo's GitHub Releases; Stable channel ignores pre-releases, Beta channel includes them; downloads the APK in-app, verifies SHA-256, installs only on a user tap.

The full design is in the approved plan (Q1–Q82 locked decisions, Stages 0–7).
