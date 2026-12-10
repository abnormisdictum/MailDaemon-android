# Third-party notices

MailDaemon Android is licensed under the GNU General Public License, version 3 (see [LICENSE](LICENSE)).
It uses the open-source software listed below. Each component keeps its own license and
copyright; the license links lead to the full terms. Thank you to all of these projects
and their authors.

Covered: the libraries packaged into the app (including the libraries they bring along). Build tools and test-only libraries are not part of the app and are not listed. The app's icons are original artwork.

This list was compiled on 2026-12-10 from the dependency information of this repository and
the registries named below. It is a best-effort credit list, not legal advice. If you notice
a mistake or a missing project, please open an issue.

## Libraries

Versions are set in `gradle/libs.versions.toml`; the exact set in a build is the result of Gradle's
dependency resolution.

| Project | Credit | License |
| --- | --- | --- |
| [AndroidX / Jetpack](https://developer.android.com/jetpack/androidx), including Compose, Material 3, Material Icons, Lifecycle, Activity, Core, Browser, Startup, Window and related modules | The Android Open Source Project | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| [Kotlin](https://kotlinlang.org) standard library | JetBrains s.r.o. and Kotlin contributors | [Apache-2.0](https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt) |
| [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | JetBrains s.r.o. and contributors | [Apache-2.0](https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt) |
| [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) | JetBrains s.r.o. and contributors | [Apache-2.0](https://github.com/Kotlin/kotlinx.serialization/blob/master/LICENSE.txt) |
| [kotlinx.atomicfu](https://github.com/Kotlin/kotlinx-atomicfu) | JetBrains s.r.o. and contributors | [Apache-2.0](https://github.com/Kotlin/kotlinx-atomicfu/blob/master/LICENSE.txt) |
| [JetBrains Annotations](https://github.com/JetBrains/java-annotations) | JetBrains s.r.o. | [Apache-2.0](https://github.com/JetBrains/java-annotations/blob/master/LICENSE.txt) |
| [OkHttp](https://github.com/lysine-dev/okhttp) | Square, Inc. and contributors | [Apache-2.0](https://github.com/lysine-dev/okhttp/blob/main/LICENSE.txt) |
| [Okio](https://github.com/lysine-dev/okio) | Square, Inc. and contributors | [Apache-2.0](https://github.com/lysine-dev/okio/blob/main/LICENSE.txt) |
| [UnifiedPush Android connector](https://codeberg.org/UnifiedPush/android-connector) | The UnifiedPush contributors | [Apache-2.0](https://codeberg.org/UnifiedPush/android-connector/src/branch/main/LICENSE) |
| [Tink for Java](https://github.com/tink-crypto/tink-java) (used by the UnifiedPush connector) | Google LLC | [Apache-2.0](https://github.com/tink-crypto/tink-java/blob/main/LICENSE) |
| [Gson](https://github.com/google/gson) (Tink dependency) | Google Inc. | [Apache-2.0](https://github.com/google/gson/blob/main/LICENSE) |
| [Protocol Buffers for Java](https://github.com/protocolbuffers/protobuf) (Tink dependency) | Google LLC | [BSD-3-Clause](https://github.com/protocolbuffers/protobuf/blob/main/LICENSE) |
| [Error Prone annotations](https://github.com/google/error-prone) (Tink dependency) | Google Inc. | [Apache-2.0](https://github.com/google/error-prone/blob/master/COPYING) |
| [JSR 305 annotations](https://repo1.maven.org/maven2/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.pom) | The JSR-305 / FindBugs project | [Apache-2.0](https://repo1.maven.org/maven2/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.pom) |
| [JSpecify](https://github.com/jspecify/jspecify) | The JSpecify authors | [Apache-2.0](https://github.com/jspecify/jspecify/blob/main/LICENSE) |
| [Guava](https://github.com/google/guava) (the `listenablefuture` artifact) | Google LLC | [Apache-2.0](https://github.com/google/guava/blob/master/LICENSE) |

License texts: [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0),
[BSD-3-Clause](https://opensource.org/license/bsd-3-clause).

Many of these libraries require that their license and copyright notices are kept when the app is
redistributed. This file and the linked license pages serve as those notices; see also the
`NOTICE` files inside the individual libraries where they provide one.
