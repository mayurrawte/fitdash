# Gym Sets and Muscle Map Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mayur logs gym sessions in openGym (or any app that writes exercise segments). fitdash shows each session's sets and reps, and a body map of the muscles worked over the last 7 days. No logging inside fitdash, no kilograms (Health Connect has no field for load).

**Architecture:** `ExerciseSessionRecord.segments` is already in the records `HealthReader.workouts()` reads, so there is no extra query. Store them on `Workout.sets`. Pure functions in `metrics/Strength.kt` map segment types to muscles and build per-exercise and per-week summaries. UI: a Sets card in `WorkoutSheet`, a Muscles card on the Activity page opening a `MusclesSheet`, and a `BodyMap` component that draws MuscleMap's SVG paths from an asset.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, JUnit 4. `JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home`, `JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true`. Test: `./gradlew :app:testPlayDebugUnitTest`.

**Base:** `main` (93a3747, v0.11.3). Branch `gym`. Ship as v0.12.0 after the 0.11.3 Play upload and the Routine rebase.

## What arrives from openGym (from its source, to confirm on the Pixel)

- One `ExerciseSessionRecord` per workout, type strength training, with title and notes.
- One `ExerciseSegment` per ticked set: start, end, `segmentType`, `repetitions`. About 30 lifts are mapped (squat, deadlift, bench press, lat pull-down, pull-up, shoulder press, rows, curls, triceps extension, lunge, hip thrust, leg press/curl/extension, raises, plank, crunch, sit-up, burpee, kettlebell swing and a few more). Every other exercise arrives as `EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING`, which names no muscle.
- Sets ticked without a time stamp, and imported workouts, have no segments.
- Weight on its own `WeightRecord`, which fitdash already reads.

## Global Constraints

- No new permissions. No network. No new dependencies (Compose `PathParser` draws the paths).
- Generic segments (`WEIGHTLIFTING`, `UNKNOWN`, `REST`, `PAUSE`) count towards sets but never colour a muscle. Rest and pause are not sets.
- A primary muscle counts 1 set, a secondary one 0.5.
- The map never uses red. Untrained muscles are the outline colour; intensity is the theme accent at increasing alpha. "Not trained for 10+ days" is information, not a warning.
- MuscleMap (Melih Colpan, MIT) credited in Settings → About with its licence text, like INDB.
- `SnapshotCache.VERSION` goes to 3 (the first open after the update does one full read, as with VERSION 2).
- British spelling. Every sheet ends with `NOT_MEDICAL`. No AI attribution in commits. Do not edit `.github/`.

## Review Focus

1. A session with no segments, or only generic ones: no Sets card, no map colour, nothing crashes. Task 2 tests.
2. Old cached `Workout` objects without `sets`: the VERSION bump must discard them, not throw on deserialise. Task 1.
3. Segments out of order, overlapping, or outside the session: sorted, clipped, never double-counted. Task 2 tests.
4. A watch that auto-segments runs or swims: only strength segment types appear in the Sets card and map. Task 2 tests.
5. Body map in all three looks (Calm, Night, Bold) and with reduce motion. Device check in Task 5.

---

## Task 0: Confirm the data on the Pixel (needs Mayur)

- [ ] Install openGym from Play, allow it to write exercise to Health Connect.
- [ ] Log a short session: 3 sets of a mapped lift (bench press), 2 sets of an unmapped one (cable fly), tick each set as it is done.
- [ ] After Task 1, check with a temporary `Log.d("fitdashG", …)` per segment: types, reps, times. Note anything different from the list above at the top of this file, then remove the log.

## Task 1: Read segments into the snapshot

**Files:** `health/Snapshot.kt`, `health/HealthReader.kt`, `health/SnapshotCache.kt`, `ui/PreviewData.kt`

- [ ] Add `data class WorkoutSet(val start: Instant, val end: Instant, val type: Int, val reps: Int) : Serializable` next to `Workout`.
- [ ] Add `val sets: List<WorkoutSet> = emptyList()` to `Workout`.
- [ ] In `HealthReader.workouts()`, fill it from `s.segments`, dropping `EXERCISE_SEGMENT_TYPE_REST` and `_PAUSE`, sorted by start.
- [ ] `CachedSnapshot.VERSION = 3`.
- [ ] Demo data: one strength session in `PreviewData` with bench press, squat and weightlifting sets, so store screenshots and previews show the feature.
- [ ] Build both flavours, run tests, commit.

## Task 2: Strength metrics

**Files:** create `metrics/Strength.kt`, `test/.../StrengthTest.kt`

- [ ] `object SegmentType` with the `EXERCISE_SEGMENT_TYPE_*` values used, kept free of Health Connect classes like `ExerciseType` in `Workouts.kt`.
- [ ] `enum class Muscle` using MuscleMap's slugs fitdash needs: chest, front-deltoid, deltoids, rear-deltoid, biceps, triceps, forearm, abs, obliques, upper-back, lower-back, trapezius, gluteal, quadriceps, hamstring, adductors, calves.
- [ ] `val SEGMENT_MUSCLES: Map<Int, Pair<Set<Muscle>, Set<Muscle>>>` (primary, secondary) for every strength segment type Health Connect defines, not only openGym's 30. Examples: bench press → chest / front-deltoid, triceps; squat → quadriceps, gluteal / hamstring, adductors, lower-back; deadlift → hamstring, gluteal, lower-back / upper-back, trapezius, forearm, quadriceps; lat pull-down → upper-back / biceps, rear-deltoid.
- [ ] `fun exercises(workout: Workout): List<ExerciseBlock>` where `ExerciseBlock(type, reps: List<Int>, restSeconds: Int?)`: consecutive sets of one type grouped; rest is the median gap between them.
- [ ] `fun muscleSets(snapshot, date, zone, days = 7): Map<Muscle, Double>` and `fun lastTrained(snapshot, date, zone): Map<Muscle, LocalDate>` over the last 28 days.
- [ ] Tests: empty sets, generic-only sets, two blocks of the same lift split by another lift, unsorted and out-of-session segments, a run with running segments (ignored), 7-day window edges across midnight.

## Task 3: Sets card in the workout sheet

**Files:** `ui/pages/WorkoutSheet.kt`, `ui/Copy.kt`

- [ ] `fun segmentName(type: Int): String` in `Copy.kt` ("Bench press", "Lat pull-down", generic → "Other lift").
- [ ] When `exercises(workout)` is not empty, a `SectionCard("SETS", trailing = "${total} sets · ${reps} reps")` after the heart-rate cards: one row per block, "Bench press · 8, 8, 6, 6 · rest 1:45".
- [ ] When the session has the strength icon but no sets, one muted line: "Log sets in an app that saves them to Health Connect, such as openGym, and they show here." No link.
- [ ] Compose preview with the demo session. Commit.

## Task 4: Body map component

**Files:** create `tools/musclemap/build.py`, `app/src/main/assets/muscles.tsv`, `ui/components/BodyMap.kt`

- [ ] `build.py` downloads MuscleMap's four `*Paths.swift` files at a pinned commit and writes `muscles.tsv`: `body` (male/female), `view` (front/back), `slug`, `side` (left/right), `path`. Same pattern as `tools/foods/build.py`. Keep MuscleMap's LICENSE text next to the script.
- [ ] `BodyMap(fill: Map<Muscle, Float>, female: Boolean, modifier)`: parses the asset once (remembered), draws front and back side by side scaled to fit, outline in `Palette.Muted` at low alpha, filled muscles in `Palette.Accent` at `0.25 + 0.75 × fill`. Slugs fitdash has no `Muscle` for are drawn as outline only.
- [ ] `female` from `Settings.gender`; male outline when unset.
- [ ] Content description lists the trained muscles in words. Commit.

## Task 5: Muscles card and sheet

**Files:** `ui/pages/ActivityPage.kt`, create `ui/pages/MusclesSheet.kt`, `ui/pages/SettingsSheet.kt`, `ui/pages/PagerScreen.kt`

- [ ] On the Activity page, after Workouts, a "MUSCLES · 7 DAYS" card with a small `BodyMap`, shown only when there is a strength set in the last 28 days. Fill = sets ÷ 10, capped at 1.
- [ ] Tap opens `MusclesSheet`: large map, then a row per muscle with sets this week, sorted most first, then "Not trained for 10+ days: hamstring, calves" from `lastTrained`. Ends with `NOT_MEDICAL`.
- [ ] Settings → About: "Muscle map — MuscleMap by Melih Colpan, MIT licence" row, opening the repo.
- [ ] Device check on the Pixel in all three looks with Mayur's openGym sessions. Commit.

## Task 6: Release

- [ ] versionCode 16 / 0.12.0, `fastlane/metadata/android/en-US/changelogs/16.txt`: "See the sets and reps of your gym sessions, and which muscles you worked this week. Log them in any app that saves sets to Health Connect, such as openGym."
- [ ] Site and README: one line about the gym view. Privacy page unchanged (no new data types).
- [ ] WIP.md handoff. Tag only when Mayur says so.

## Later (option 2, not in this plan)

fitdash's own gym log with kilograms, progress per lift and personal bests, exercise list from free-exercise-db (Unlicense). Decide after 1–2 weeks of using openGym with this release.
