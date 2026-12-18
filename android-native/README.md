# GaitInsight

Film 20 seconds of running each day. GaitInsight scores your form out of 100, tells you
whether you look rested or fatigued compared with your own normal, and suggests what to do today.
Everything runs on the phone: videos are analysed with MediaPipe Pose Landmarker and deleted straight after.

Final-year project, Thomas McCarthy (21327696).

## Modules

| Module | What it is |
| --- | --- |
| `gait-core` | Pure Kotlin analysis engine: gait metrics from pose landmarks, form score, readiness (fatigue) estimate, suggestions. No Android code, fully unit tested. |
| `app` | Android app (Kotlin, Jetpack Compose, CameraX, MediaPipe). |

### How the analysis works

1. **Pose:** MediaPipe finds 33 body landmarks in each frame (up to 30 fps, shrunk to 640 px).
2. **Steps:** the hips are lowest at mid-stance, once per step; peaks in hip height give step times.
3. **Metrics** (distances as % of leg length, so camera distance doesn't matter): cadence, rhythm
   variability, vertical oscillation (bounce), trunk lean, overstride, knee bend at landing,
   foot strike, and left/right step-time and knee asymmetry.
4. **Form score:** 100 minus weighted, capped penalties per metric (the approach of
   `FormScoreCalculator` in `form_score_classifier.py`, rebuilt on video-measurable metrics).
5. **Readiness:** the first 5 checks on fresh days form a personal baseline. Each day, signals linked
   to running fatigue (lower cadence, more variable rhythm, more lean, more asymmetry, lower form score)
   are compared with that baseline and blended 60/40 with a 3-question check-in (sleep, soreness, energy).
6. **Suggestions:** rule-based, plain language, training guidance only.

## Build

Needs JDK 17+ and the Android SDK (Android Studio sets this up).

```
./gradlew :gait-core:test :app:testDebugUnitTest   # unit tests
./gradlew :app:assembleDebug                       # debug app
./gradlew :app:assemblePreview                     # optimised APK you can install directly on a phone
./gradlew :app:bundleRelease                       # Play Store bundle (needs your upload key)
```

The pose model (`pose_landmarker_full.task`, about 9 MB) downloads automatically on the first build.

## Before publishing

See the test plan in the project doc. Still to do: choose the final application ID (it can't change
after the first upload), app icon, signing key, privacy policy page and store listing.
