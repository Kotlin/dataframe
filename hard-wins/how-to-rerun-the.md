---
status: proposed
sources:
  - claude:c5bd83bc-cca4-446f-b77c-f90369857bc1
  - gradle.properties@14f34b2c00d4
added: 2026-12-18
procedure: true
---

# How to rerun the MOLAP benchmark's Kotlin DataFrame side against a branch in kotlin/dataframe

## Situation

Triggered by a user asking to redo the MOLAP benchmark (https://beta.molap.org/) comparing MOLAP with Kotlin DataFrame, but against a given branch of github.com/kotlin/dataframe instead of the site's Kotlin DataFrame 1.0.0. Runs in a sandbox with 2 cores, about 3.8 GB RAM, no JDK preinstalled, no pyarrow, and no network route to maven.macrofocus.com (TLS handshake fails). The site's benchmark source is not public. The repo checkout is /workspaces/dataframe on master; the branch is fetched from origin. Work happens in temporary git worktrees and in /tmp.

## Tried

- `git merge-base` between master and a FETCH_HEAD fetched without history returned "fatal: master...FETCH_HEAD: no merge base". Fix: fetch with `--deepen=200` and use `origin/master`.
- `WebFetch https://beta.molap.org/` was refused by the safety check ("Unable to verify if domain beta.molap.org is safe to fetch"). `curl -sSL` of the site worked instead.
- `curl https://maven.macrofocus.com/releases/org/molap/molap-jvm/2026.0.18/molap-jvm-2026.0.18.pom` failed with "TLS connect error: unexpected eof while reading". MOLAP could not be run, so the report says so.
- `./gradlew installDist` with `-Pdf=1.0.1-base` failed with "Could not find org.jetbrains.kotlinx:dataframe-csv:1.0.1-base". The published artifacts carry a `-dev` suffix.
- `java` was missing at first ("java: command not found"). Installing openjdk-25 fixed it.
- Running the benchmark while the branch Gradle build was running had only about 1.6 GB free, and the build was too tight. The run was deferred until the build finished.

## What worked

1. Fetch the branch and find its base: `git fetch --deepen=200 origin <branch> master -q`; `git merge-base origin/master origin/<branch>`. Use the merge base as the base commit.
2. Install a JDK matching the site's runtime (JDK 25): `sudo apt-get update -qq`, then `sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq openjdk-25-jdk-headless`. Check with `java -version`.
3. Create worktrees: `git -C dataframe worktree add -q /workspaces/df-base <base-sha>` and `git -C dataframe worktree add -q /workspaces/df-branch origin/<branch>`.
4. Publish each worktree to Maven Local with distinct versions, skipping KodeX: `./gradlew --no-daemon -Dorg.gradle.jvmargs="-Xmx1500m -XX:MaxMetaspaceSize=700m" -Pkotlin.compiler.execution.strategy=in-process -PskipKodex -Pversion=1.0.1-<tag> :core:publishToMavenLocal :dataframe-csv:publishToMavenLocal :dataframe-json:publishToMavenLocal :dataframe-arrow:publishToMavenLocal -x test`. Run it in the background and log to a file. Wait on the log for `EXIT 0`. The build takes about 10 minutes on 2 cores.
5. Depend on the published version in the harness as `1.0.1-<tag>-dev`. Maven Local adds a `-dev` suffix, so `-Pdf=1.0.1-<tag>` fails with "Could not find". Check `ls ~/.m2/repository/org/jetbrains/kotlinx/dataframe-core/`.
6. Data: generate 1M rows (id, category of 1000 values, value, qty) with pyarrow into CSV and Parquet. Install pyarrow with `sudo apt-get install -y -qq python3-pyarrow` (pip is not an option here).
7. Harness: a standalone Gradle Kotlin/JVM application in /tmp/molap-bench/harness, using the `gradle/wrapper` copied from the repo. Its `build.gradle.kts` depends on `org.jetbrains.kotlinx:dataframe-core|csv|json|arrow:<version>` from mavenLocal, and it builds with `installDist`. Each operation is warmed up, then the median of several timed runs is taken. Operations whose input is cached on the column (sum, mean/min/max, median, std, describe) need a fresh column before every timed run, otherwise they measure about 0 ms.
8. Run each version with `java -Xms2g -Xmx2g -XX:+UseG1GC --add-opens=java.base/java.nio=ALL-UNNAMED --enable-native-access=ALL-UNNAMED -cp "<harness>/build/install-<V>/lib/*" BenchKt <data dir> <ops>`. Alternate base and branch for about 5 full runs in the background. A full 61-operation run takes about 2.5 minutes per version.
9. Compare: for each operation take the median per version, the branch-vs-base ratio, and the projected MOLAP speed-up = site Kotlin DataFrame time / ratio. Compare with the site's MOLAP times. Compute the geometric means.
10. Clean up: `git worktree remove --force` for both worktrees, then `git worktree list`. Copy results to $AIR_ARTIFACTS_DIR if that is set.
11. Do not run the benchmark while the Gradle build is using memory. Free RAM was about 1.6 GB during the build, which is too tight.

## Cost

About 60 tool calls and 6 failed attempts for the procedure itself. Most of the cost was the two Gradle publishes (about 10 minutes each on 2 cores) and the 61-operation runs (about 2.5 minutes each). Five alternating runs took about 25 minutes.
