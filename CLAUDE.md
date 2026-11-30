# WatermelonDS Smooth: context for Claude Code

Fork of SapphireRhodonite/WatermelonDS (melonDS for Android), renamed **WatermelonDS Smooth**
(package `me.magnum.watermelonsmooth`, installs next to the original `me.magnum.melondualds`). Work happens on
branch **`smooth-pacing`** of `dawidpolaczyk/WatermelonDSsmooth`. Upstream base commit: `1912886c` (0.8.0).

The user tests on a **Retroid Pocket Duo** (both panels 120 Hz, Android 16) and an **AYN Thor**, with Vulkan +
Turnip + Low latency + DraStic-style presentation + Low-latency touch screen. They own a real DSi XL and judge
motion against it and against SeedlessDS (DraStic core), which is "perfect" for smooth motion (not a lag reference).

## How to work with this user
- **Measure, don't guess.** Get data from the device (Perfetto trace, adb) before changing behavior.
- Short answers. No root. adb from this PC works (use the SDK adb v37 or `ADB_LIBUSB=1`; the v36 copy in
  `C:\Program Files\platform-tools` doesn't see the Duo). In Git Bash set `MSYS_NO_PATHCONV=1` for adb paths.
- Local build (preferred, faster than CI): JDK `C:\Program Files\Zulu\zulu-21`, rustup + `aarch64-linux-android`,
  NDK 28.0.13004108, CMake 3.22.1, MSVC present. `local.properties` (forward slashes!) holds sdk.dir and the CI
  test key (`.github/ci-test-keystore.jks`, pass `testpass`, alias `melonds`) so builds install over CI builds.
  `gradlew :app:assembleGitHubProdRelease -PsmoothAbis=arm64-v8a` → `app/build/outputs/apk/gitHubProd/release/`.
  First build ~11 min. Shader-header regeneration is skipped on Windows (headers are committed); with
  `core.autocrlf=true` the build leaves line-ending-only changes in `*ShaderData.h` and the submodule: discard them.
- CI: pushing to `smooth-pacing` runs `.github/workflows/smooth-build.yaml` (~12 min, artifact `WatermelonDS-Smooth-apk`).

## What the patch contains
1. **DraStic-style presentation** (setting `drastic_presentation`, default on): plain 60 fps timer, every frame
   shown exactly once, in order.
   - `FrameQueue.cpp` `sanitizePolicy`: backlog 2, block enqueue (bounded 100 ms wait), no drops/steal/reuse.
   - `VulkanSurfacePresenter.cpp`: top-screen swapchain FIFO (`wantsFifoSwapchain`), rebuilt when the option
     or surface role changes. `VulkanFrameRenderCoordinator.kt`: present on ready. `GlContext.kt`: swap interval 1.
   - Result: on-screen cadence measured "ok 60 bad 0", motion confirmed smooth by the user.
2. **Low-latency touch screen** (setting `touch_screen_low_latency`, default on): a surface showing only the DS
   bottom screen keeps the non-FIFO present mode. Measured no clear effect; kept so the bottom panel isn't FIFO.
3. Build/CI: package rename, app name, `-PsmoothAbis`, fixed test signing key, upstream nightly workflow disabled.

The lag/pacing readout, `profileable` manifest flag and other debug code were removed on 2026-11-30. To trace
the app's own ATrace markers again, temporarily add `<profileable android:shell="true"/>` to the manifest.

## Updating to a new upstream WatermelonDS version
The fork is kept as **one squashed commit** on top of upstream (currently on 0.8.0 `1912886c`). Keep it that way:
amend that commit instead of adding new ones, so each update replays a single commit.
```
git remote add upstream https://github.com/SapphireRhodonite/WatermelonDS.git   # first time only
git fetch upstream
git rebase upstream/<new-version-branch-or-tag>      # resolve conflicts, then: git rebase --continue
gradlew :app:assembleGitHubProdRelease -PsmoothAbis=arm64-v8a, adb install -r, test on the Duo
git push --force-with-lease origin smooth-pacing
```
Conflicts most likely in `VulkanSurfacePresenter.cpp`, `FrameQueue.cpp`, `MelonDSAndroidJNI.cpp`,
`VulkanFrameRenderCoordinator.kt`, `app/build.gradle.kts` (package id, smoothAbis) and `strings.xml`.
Then update the base commit above and regenerate `D:\dev\watermelonDSsmooth\watermelonds-smooth.patch`
(`git diff --binary <upstream-base> HEAD -- . ':!CLAUDE.md'`). Pre-squash history: local branch
`backup/smooth-pacing-before-squash` (this PC only).

## Removed (don't re-add without new evidence)
Display-synced timer locking, 120 Hz every-2nd-vsync decimation, timestamped cadence presentation
(desiredPresentTime), screen-driven pacing, frame-to-compositor alignment controller, extra FIFO swapchain image,
presenting the top surface before the bottom one (no gain).

## Input lag findings (Perfetto, Duo, 2026-11-30)
- The presenter thread presents both panels sequentially. Most present time is a sleep inside Android
  `queueBuffer` until that panel's vsync (SurfaceFlinger still holds the previous unlatched buffer, BLAST
  back-pressure). It's waiting for SF's latch, not extra lag: reordering surfaces changed nothing.
- The top panel is always GPU (client) composited because of SystemUI `ScreenDecorHwcOverlay` (affects every app,
  not fixable without root). Our layers are DEVICE composited. Unsignaled-fence latch deferrals: negligible.
- Emulated frame start → top SF latch: Smooth ~17–18 ms mean vs original WatermelonDS 19.6 ms (the original's
  emu frame takes longer and its presenter CPU-waits the frame GPU). So Smooth is not slower than the original.
- Trace recipe: Perfetto config with ftrace sched + atrace gfx/view/hal/input + `atrace_apps`, 20 s, piped via
  `adb shell perfetto --txt -c -`; analyze with `pip install perfetto` (TraceProcessor). Useful counters:
  `BufferTX - <layer>` (decrement = SF latch), `HW_VSYNC_<display>`, `hasClientComposition`.
  Display 4630947039571902866 = top panel (1920×1080), 4630946671160541331 = bottom (1280×960).
