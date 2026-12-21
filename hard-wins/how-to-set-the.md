---
status: proposed
sources:
  - claude:7cd001f2-6ae3-4f7e-b904-8194b35e7c87
  - examples/projects/kotlin-spark/build.gradle.kts@branch:examples-ktlint-version
  - examples/projects/android-example/app/build.gradle.kts@branch:examples-ktlint-version
added: 2026-12-21
procedure: true
---

# How to set the ktlint version from the version catalog in the examples projects of kotlin/dataframe

## Situation

Triggered by a user asking to make the ktlint version in the /examples projects follow the version declared in the libs.versions.toml files (for example ktlint { version = libs.versions.ktlint.asProvider() }) and open a PR. Runs in the github.com/kotlin/dataframe checkout at /workspaces/dataframe (repo root has the main gradlew). The examples live under examples/projects and examples/projects/dev. No JDK is installed in this environment, so Gradle cannot run there. The gh CLI is available and can create PRs. The examples/projects/kotlin-spark project has no gradlew of its own; use the root wrapper.

## Tried

- `ls gradlew && timeout 500 ./gradlew -q ktlintCheck --dry-run` run inside examples/projects/kotlin-spark failed with exit code 2: "ls: cannot access 'gradlew': No such file or directory". The example projects have no wrapper of their own.
- `/workspaces/dataframe/gradlew -q -p . ktlintCheck --dry-run` run from the project directory failed with "JAVA_HOME is not set and no 'java' command could be found in your PATH". The exit status printed was 0 only because of the pipe to tail, so it does not show success. No local build was possible.

## What worked

1. Find the projects that have a ktlint block: from examples/, run `grep -rln "ktlint" --include=*.kts --include=*.toml . | grep -v /build/` and `grep -rn "ktlint" --include=*.kts --include=*.toml . | grep -v /build/`. Most projects already contain `ktlint { version = libs.versions.ktlint.asProvider() ... }`, so only the ones missing it need editing.
2. Find the gaps: compare each build.gradle.kts with its counterpart under projects/dev/ (for example `diff dev/kotlin-spark/build.gradle.kts kotlin-spark/build.gradle.kts`). Check that `grep -n -A3 "^ktlint {" */build.gradle.kts` shows the version line in every project that applies the ktlint plugin. In this session, the missing ones were kotlin-spark and android-example/app, each in both projects/ and projects/dev/. The android ktlint block belongs in app/build.gradle.kts, where the plugin is applied.
3. Append the block to each file that lacks it: `printf '\nktlint {\n version = libs.versions.ktlint.asProvider()\n}\n' >> <file>`.
4. Match the existing style: in the other projects, the block contains a comment line after the version line. Insert it with `sed -i 's|^ version = libs.versions.ktlint.asProvider()$|&\n // rules are set up through .editorconfig|' <file>`. Then check with `git diff`.
5. Projects that do not apply the ktlint Gradle plugin are left alone. kotlin-dataframe-plugin-kotlin-toolchain-example takes the version from the catalog through a ktlint-cli dependency, so it needs no change.
6. Commit and open the PR from /workspaces/dataframe: `git add examples/projects && git commit -q -m "<message>" && git push -q -u origin <branch>`. Then `gh pr create --base master --title "<title>"`. The push output prints the PR URL and the PR number.
7. If no JDK is available, skip the local Gradle check. Say in the PR summary that the change could not be built here, and that CI should confirm it.

## Cost

About 15 tool calls in total. Two failed attempts at a local Gradle check (wrong wrapper path, then missing JAVA_HOME). Both were spent on checking the change, not on making it.
