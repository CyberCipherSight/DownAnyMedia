# Android startup performance

## Design

The native Android starting window displays the app icon on a branded background. Flutter renders the home page before initializing the media engine or Google Mobile Ads. The engine panel displays real stage transitions rather than a fabricated countdown. A user can paste a URL while initialization finishes.

- EngineRuntime initializes the upstream Python/yt-dlp and FFmpeg packages once per process. The upstream library retains extracted files in noBackupFilesDir.
- EngineStartupCache stores successful FFmpeg probe metadata in private SharedPreferences. It validates the executable and package/library fingerprints, Android build and ABI. Missing or changed files invalidate the cached probe. Manual engine refresh and first video processing after reading a disk-cached probe execute FFmpeg again.
- A failed FFmpeg probe is never cached as a success. Engine status reads are coalesced by the Flutter controller.
- yt-dlp updates do not block app startup. An extractor failure may trigger a rate-limited update and retry; downloads check for an update when due. Successful checks are retained for 24 hours, failed attempts for one hour.
- Ads are initialized only after the home screen and engine status are ready. Notification permission is deferred until a download is started.
- The previously verified Pinterest public video/HLS resolver and separate audio/video merge path are included.

## Measurements — 2026-12-01

Debug builds, Flutter 3.41.4, existing Android application data retained. Baseline was the previously installed debug build on each device. Each new sample used adb shell am force-stop followed by adb shell am start -W; the Android ActivityTaskManager Displayed event was cross-checked. The three new measurements are individual samples, not a statistically controlled release-build benchmark.

| Device | Prior installed build, first frame | First launch after upgrade | Cached cold launch 1 | Cached cold launch 2 |
| --- | ---: | ---: | ---: | ---: |
| Redmi K50i / ARM64 / Android 13 | 12984 ms | 3042 ms | 2195 ms | 2191 ms |
| Waydroid / x86_64 | 11260 ms | 1405 ms | 1169 ms | 1219 ms |

Native engine status latency (DAMStartup engine_ready_ms):

| Device | Cache miss | Cache hit 1 | Cache hit 2 |
| --- | ---: | ---: | ---: |
| Redmi K50i | 361 ms | 66 ms | 35 ms |
| Waydroid | 146 ms | 35 ms | 47 ms |

The Flutter engine-ready marker is relative to the Flutter state stopwatch, not Android process launch. Do not add or compare the two clocks as though they share the same origin. No app data was cleared, so first-install extraction time is not measured here.

## Regression checks

- Flutter unit/widget test suite.
- Per-ABI Android debug APK builds (arm64-v8a, armeabi-v7a, x86_64).
- Upgraded and launched the ARM64 and x86_64 builds on physical Android and Waydroid.
- Verified offline Waydroid startup, cached native engine readiness and received share intent. Waydroid had no external network route; online download regression there was not completed.
- Shared a Pinterest short URL to the physical device, selected Video, and downloaded to public Downloads. FFprobe verified H.264 video at 720x1280, AAC audio, duration 72.238005 s and size 14793756 bytes.
- Existing app data and release signing configuration were not erased or replaced.

## Repeat a cold-start measurement

Use your own device serial and installed debug or release variant:

    adb -s DEVICE shell am force-stop com.downanymedia.app
    adb -s DEVICE shell am start -W -n com.downanymedia.app/com.example.down_any_media.MainActivity
    adb -s DEVICE logcat -d -s DAMStartup:I flutter:I ActivityTaskManager:I

For a first-install comparison use a separate disposable Android instance or test profile; do not clear a user's app data. For release performance, compare matched release builds under controlled conditions and record multiple cold-start samples.
