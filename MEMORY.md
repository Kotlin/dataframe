# Memory

## Index
- [[hard-wins/gradle-publishtomavenlocal-of-two]] Gradle publishToMavenLocal of two dataframe versions needs a -dev suffix in the resolved version: Building against the suffixed version 1.0.1-base-dev, which appears under ~/.m2/repository/org/jetbrains/kotlinx/dataframe-core/.
- [[hard-wins/kotlin-dataframe-column-statistics]] Kotlin DataFrame column statistics cache makes repeated benchmark timings near zero: Preparing a fresh column before every timed run through a setup-aware timer (Prepared), so the untimed setup gives each run an uncached column; the reruns then reported real times such as 'sum of a column 3.510' and 'describe 795.693'.
