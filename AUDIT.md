# Source and dependency audit

The independent engine comes from [the Studio commit](https://github.com/kaizen-flims/Premiere-Pro-IDE/commit/9148aae6b91864715138ff427cd5284bfa5506da) on feature/audio-suite-studio. Three files were extracted from the Git objects without edits. The source branch remains intact.

| Original path | Git blob |
| --- | --- |
| studio/src/main/java/air/podium/studio/Engine.kt | ed99df4edaf63ea3abfcb0b72b2d646faab5840c |
| studio/src/main/java/air/podium/studio/Projects.kt | 6751155e5c9f72bbd58ee55a5da6aba104605365 |
| tests/StudioTest.kt | f65f3033b497f9f234cdef8dbbf55c3e8dcace13 |

The first two files now live in engine/src/main/kotlin/air/podium/studio. The test lives in engine/src/test/kotlin/air/podium/studio. Use git hash-object on each file to compare. Java I/O, NIO, UUID and Kotlin math are the engine dependencies. Java Sound is confined to JVM tests. No BitChord or Podium Air implementation, binaries, samples, karaoke models, branding assets, keys or build history were imported.

The new app uses Android platform APIs, the engine and the Kotlin standard library. The device supplies the speech service. No voice model is redistributed. Review the selected engine's output terms before commercial distribution of a recording.

[Kotlin](https://kotlinlang.org/docs/faq.html) and [JetBrains annotations](https://github.com/JetBrains/java-annotations) use Apache-2.0. [Apache explains compatibility with GPLv3](https://www.apache.org/licenses/GPL-compatibility.html). Android packages retain the notices in app/src/main/assets. The JDK, Android SDK, Gradle and build plugins are build tools. Review the CI runtime dependency report when adding libraries or changing plugin versions.

Format version 1 stores song metadata and clip references by UUID. Saves sync a temporary file and replace the live file atomically, retaining a previous readable version. A newer unknown format is rejected. Referenced sample files are not embedded. The JVM test exercises damaged-file recovery, undo and redo, split continuity, stereo routing, WAV readability, cancellation and a single final-export prefix.

The initial GitHub Actions runtime report resolved org.jetbrains.kotlin:kotlin-stdlib:2.1.20 and org.jetbrains:annotations:13.0 alongside the local engine module. Both debug and unsigned release assemblies passed for both flavors.
