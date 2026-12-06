# EFitMi: working notes

Read `README.md` first for what this is and how accurate it currently is.
These are the things that are easy to get wrong and expensive to rediscover.

## The one rule

**Every number the app shows must trace back to something the person
supplied: their front photo, their side photo and the height they typed.**
An assumed value that reaches a result (a default height, a guessed body
size, a fallback width) is the bug this project exists to avoid, however
plausible the output looks. The first version failed exactly here.

Consequences to preserve:

- **There is no default height.** `Measurer.measure` takes a height and
  refuses if it is not in the range the model was validated on. Don't add
  a fallback.
- **Refuse rather than guess.** Cropped feet, a body too small to pin the
  scale, an unreadable outline: each is a `Refusal` with a sentence telling
  the person what to fix. Never return a number from photos that can't
  support one.
- **Each photo is scaled from its own pixel height.** Front and side photos
  of one capture differ in scale by a median of ~5% (11% at p90). Never share
  one scale between them. A test guards this.
- **The segmentation threshold (`PERSON_THRESHOLD = 0.5` in the app) is an
  untuned assumption that reaches every result.** It sets how wide every
  silhouette is. There is no data to tune it on (BodyM has masks, no photos),
  and tuning it to one person's tape measure would be fitting to a test set.
  Change it only with a measurement behind the change, and say so.

## The one exception, and what it costs

The fitted model (`core/src/main/resources/.../girth-model.txt`) is the only
place constants from other people's data enter. That is allowed on two
conditions, and neither may be dropped:

1. **Fit and score on different people.** Split by *subject*, never by photo:
   several photos of one person share silhouettes and would leak between
   fitting and scoring. Never tune anything on test A or test B.
2. **Ship the held-out error with the model.** `GirthModel` carries the mean
   and 90th-percentile error per girth and `Measurer` returns them next to
   each number. A figure without its error bar is the old bug in a new place.

BodyM is CC BY-NC 4.0: development and research only. Anything fitted to it
must be re-derived from consented data before a commercial release.

## Architecture

`core/` is pure Kotlin with **no Android classes**, so the code validated on a
laptop is the code that ships in the app. Keep it that way: no `android.*`
imports, no files, no clocks. Masks come in as `Mask`; where they came from is
not core's business.

Flow: `Mask` -> `Silhouette` (largest piece, in-frame check, scale) ->
`Profiles` (torso-only width from the front, depth from the side) ->
`LevelProfile` (47 levels, ellipse perimeter at each) -> `GirthModel` (ridge
weights) -> `Girth`s.

`validation/` trains and scores against BodyM using the same core. There is
deliberately no second implementation of the geometry: an earlier version of
this project kept a Python and a TypeScript copy and spent effort keeping
them in step.

`app/` is the only place Android classes live. The in-app camera
(`camera/CameraScreen.kt`) refuses to shoot unless the phone is within
`MAX_TILT_DEGREES` of upright (`camera/Tilt.kt`, the one part with JVM tests); that
limit and the framing guide lines are usability choices, not measured, so change
them only with a reason. Flow: camera or gallery photo ->
`PhotoLoader` (upright, at most 1024 px) -> `PersonSegmenter` (ML Kit, behind an
interface so it can be replaced) -> `Confidence` -> `toMask` -> core's
`Measurer`. The logic that does not need Android (`Confidence`, the red
overlay, height parsing) is plain Kotlin with JVM tests; the ML Kit call, photo
decoding and the Compose screen cannot be tested without a device, and nothing
has run on one yet.

## Things that bit us

- **A JVM that runs out of memory writes its whole heap into the current
  folder** (`java_pid<N>.hprof`, 755 MB here), and `git add -A` will stage it.
  It happened once, in a full Android rebuild at Gradle's default 512 MB; 13
  later builds under varied conditions did not reproduce it, so the cause is
  unconfirmed. `gradle.properties` now gives Gradle 2 GB and `*.hprof` is
  ignored. Look at what is staged before every commit, and treat any staged
  file over a megabyte as a mistake until proven otherwise.
- **A dependency can add permissions you never chose.** ML Kit merged
  `INTERNET` into the app, so "photos never leave the phone" would have been
  only a promise. The app manifest removes it (`tools:node="remove"`). After
  any dependency change, check what shipped:
  `apkanalyzer manifest permissions app/build/outputs/apk/debug/app-debug.apk`.
  Removing it is untested on a device; if ML Kit crashes there, that line is
  the first suspect.
- **ML Kit's native library is 15-20 MB per CPU type and only the 64-bit
  builds are 16 KB-page aligned.** Phones with 16 KB pages cannot load the
  32-bit ones, so the app ships only `arm64-v8a` and `x86_64`. Re-check
  alignment (ELF `LOAD` segments, `p_align` must be a multiple of 0x4000)
  when ML Kit is updated.

- **A hard step in a test body breaks resolution tests.** Comparing a profile
  at two resolutions fails at the exact level where the synthetic body changes
  shape, because each rendering lands on a different side of the edge. Compare
  only levels clear of the steps (`torsoLevels` in `LevelProfileTest`).
- **`./gradlew -q` hides test failures.** The `FAILED` lines are lifecycle
  output and quiet mode suppresses them, so a loop that greps for them reports
  "all green" no matter what. Read `core/build/test-results/test/*.xml`
  instead.
- **`mavenCentral()` returns HTTP 429 in the cloud sandbox.** It resolves to
  `repo.maven.apache.org`; `settings.gradle.kts` points at `repo1.maven.org`,
  which serves the same artifacts.
- **Gradle 8.14 cannot run on JDK 25.** Its embedded Kotlin compiler cannot
  parse the four-part version `25.0.5.1` and the build dies with the bare
  message `25.0.5.1` (`IllegalArgumentException` in `JavaVersion.parse`). The
  wrapper is on Gradle 9.9.3, which works on 21 and 25 (both tested; core
  tests and the validation report identical on each). A new JDK can break the
  build the same way, so re-test on the newest one before telling someone to
  install it.
- **`tools/fetch-bodym.sh` used to die after the first split.** `pipefail`
  plus one failed `curl` aborted everything, and connections were being reset
  at 16 in parallel (not at 6; the proxy is the likely cause but that was not
  confirmed). It now runs 8, retries only what is missing, and lists what is
  still absent. Keep it re-runnable.
- **Check what a "refused" count really means before quoting an error.** 26-46%
  of BodyM photos are refused (feet cropped in the side view). Error figures
  describe only the photos that were read; say so wherever they are quoted.
- **Don't trust a one-off result that says "nothing happened".** A mutation
  check once reported every guard untested because the script grepped output
  that `-q` had removed. Verify the harness can see a failure before believing
  it can't see any.

## Verifying changes

```bash
./gradlew :core:test                                  # fast, no data needed
./gradlew :validation:run --args="report"             # needs data/bodym; ~40 s
./gradlew :app:testDebugUnitTest :app:assembleDebug   # needs the Android SDK; app tests are in
                                                      # app/build/test-results/testDebugUnitTest/*.xml
```

The cloud sandbox has no hardware virtualisation (`/dev/kvm`), so an emulator
cannot run there. Anything that needs a running Android (the camera, ML Kit,
the screen) is verified on a phone, and is unverified until someone has done it.
Backtick test names in the app cannot contain `:` (the compiler rejects them).

When you add a test for a bug, **reintroduce the bug and confirm the test
fails.** Done today for: side scaled with the front's scale, arms counted as
torso, stray pieces kept, cropped photos accepted, ellipse replaced by a
circle. Each is caught by the intended test. A test that can't fail is worse
than none, because it reads as evidence.

If you change the geometry, the shipped model is stale: refit with
`train --write`, then `report --write`, and commit both with
`docs/validation.md` so the README's numbers stay true.

## Scope

In: capture-to-girth measurement for chest, waist and hip, validated on real
data. Out until asked: fabric capture, garment generation, try-on, accounts,
persistence, an iOS app, and automatic card detection (no card is used any
more). Shoulder width needs its own model and is not done. Flag scope creep
rather than building it.

The Android app (`app/`) needs the Android SDK. In the cloud sandbox, which is
wiped between sessions, run `bash tools/install-android-sdk.sh` (needs the
`dl.google.com` host, which the "EFitMi" environment allows). Without an SDK
`:core` and `:validation` still build and test: Gradle only asks for the SDK
when an `:app` task runs. On a personal machine use Android Studio instead.

Android library versions are not guessable: the newest Compose needs a newer
`compileSdk` than the newest platform you would assume (it wanted 37.1 or
later). Read versions from Google's Maven index
(`https://dl.google.com/dl/android/maven2/<group>/<artifact>/maven-metadata.xml`)
and let the build's error message name what it needs.
