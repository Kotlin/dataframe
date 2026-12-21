---
status: accepted
sources:
  - claude:c5bd83bc-cca4-446f-b77c-f90369857bc1
added: 2026-12-18
harmful: 1
---

# Gradle publishToMavenLocal of two dataframe versions needs a -dev suffix in the resolved version

## Situation

After publishing dataframe modules to Maven Local with a custom -Pversion, a separate Gradle project that depends on the published version fails to resolve it, because the published artifacts carry a -dev suffix in their version directory.

## Tried

- Building the harness with -Pdf=1.0.1-base, which failed to resolve org.jetbrains.kotlinx:dataframe-core:1.0.1-base from Maven Local and Maven Central.

## What worked

Building against the suffixed version 1.0.1-base-dev, which appears under ~/.m2/repository/org/jetbrains/kotlinx/dataframe-core/.

## Cost

One failed Gradle resolution run (about 23 s) before the version directory was inspected and the harness was rebuilt against 1.0.1-base-dev.
