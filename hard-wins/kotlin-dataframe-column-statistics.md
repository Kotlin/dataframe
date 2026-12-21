---
status: accepted
sources:
  - claude:c5bd83bc-cca4-446f-b77c-f90369857bc1
  - core/src/main/kotlin/org/jetbrains/kotlinx/dataframe/impl/columns/ValueColumnImpl.kt@14f34b2c00d4
added: 2026-12-18
harmful: 1
---

# Kotlin DataFrame column statistics cache makes repeated benchmark timings near zero

## Situation

Timing a repeated sum, median, standard deviation or describe on the same column measures a cached result: the ValueColumnImpl keeps a statistics cache per column, so later runs return almost immediately (about 0 ms).

## Tried

- Timing the same column's sum repeatedly, which reported 0.00 ms for 'sum of a column' in the first smoke run on both versions.

## What worked

Preparing a fresh column before every timed run through a setup-aware timer (Prepared), so the untimed setup gives each run an uncached column; the reruns then reported real times such as 'sum of a column 3.510' and 'describe 795.693'.

## Cost

A first benchmark pass produced misleading near-zero numbers for the statistics operations, which had to be redone with per-run preparation before the comparison was valid.
