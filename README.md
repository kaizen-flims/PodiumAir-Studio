# PodiumAir Studio

An offline Android workstation in early development. Studio has its own repository, build, app identity and release schedule. It runs independently of Podium Air.

## Try the development build

Create a project, scroll across the 16-step grid and tap steps to toggle them. Change tempo, mute or solo a track, and press Play. Edits save in the app's private projects directory. WAV export opens Android's document picker. Choose a destination outside app storage for a copy that survives uninstall.

The first editor uses five fixed instrument tracks and a single bar. The engine also supports sample playback, clip splits, fades, gain, pan, volume automation and ordered effects. Full arrangement, audio import and recording, piano roll, mixer UI, portable project backups and the in-app download flow are still in development. There is no stable production release yet.

## Build

Use JDK 17, Gradle 8.11.1 and Android SDK 35. From the repository root run

    gradle :engine:check :app:assembleStandaloneDebug :app:assemblePodiumAirDebug

The engine tests use the JDK WAV reader. Android builds exclude test sources. CI checks both flavors and builds unsigned release candidates. Debug builds use air.podium.studio.debug. Avoid storing important work only in a debug build.

| Distribution | Final stereo WAV |
| --- | --- |
| standalone | Project mix |
| podiumAir | One spoken opening, then the project mix |

The Podium Air flavor synthesizes “This song is created with PodiumAir Studio.” using an installed offline English Android TTS voice. If synthesis fails, export reports the problem. The voice never enters the editor, playback or stored projects. The engine test uses a known PCM fixture to check prefix placement.

## Updates

Both release variants share air.podium.studio, one Studio signing certificate and one increasing studioCode in gradle.properties. They replace one another on compatible upgrades. The arrangement and project IDs remain in the same app storage. Clearing data or uninstalling can remove projects. Save a backup before changing devices. Android controls installation and upgrade prompts.

## License and origin

The original Studio code in this repository is licensed under GPL-3.0-only. See [LICENSE](LICENSE) and [the migration and dependency audit](AUDIT.md). Third-party libraries retain their respective licenses.

See [signing and release setup](SIGNING.md) for first-time provisioning, recovery and upgrade checks.
