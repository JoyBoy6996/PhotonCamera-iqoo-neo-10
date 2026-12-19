# iQOO Neo 10 imaging (I2405)

A main-camera-only, rootless, quality-first preset. It matches vivo/I2405 only. Other phones retain upstream defaults. Tested hardware: OriginOS 17, Android 17, build PD2453EF_EX_A_17.2.11.5.W30.

## Camera map and research

| Direct ID | Sensor | Verified normal RAW size | CFA | Reported ISO |
| --- | --- | --- | --- | --- |
| 0 | Sony IMX882 main | 4096 × 3072 | BGGR | 72–3200 |
| 1 | GC32E1 front | 3264 × 2448 | RGGB | 50–1600 |
| 3 | GC08A8 ultrawide | 3200 × 2400 | BGGR | 50–800 |

The independent Camera Lab captured JPEG and RAW_SENSOR on IDs 0, 1, 2 and 3. ID 2 is the logical rear camera containing 0 and 3; excluded by default to avoid duplicate rear lenses. The production I2405 app now exposes only direct ID 0; IDs 1, 2 and 3 and other discovered/virtual lenses are excluded even if previously saved preferences mention them. The other sensor rows are historical laboratory results. No root, system modifications or package spoofing are required for these tested normal modes. Use the default application ID (debug build has the upstream .debug suffix).

## Initial tuning

- Use Camera2 noise coefficients for the IMX882 where valid, retain dynamic black and white levels, CFA, matrices and shading metadata from the capture. The existing upstream fallback is used on invalid/missing metadata.
- Upstream HDR+ alignment, adaptive exposure, multi-frame merging, denoise and rendering are retained. Initial main stack budget: 20 frames (default, not measured optimum).
- Main RAW MAX sharpening 0.85 (upstream default 1.0). Initial conservative choices, not measured MTF calibration. Native scale is retained; no synthetic resolution is enabled by the profile.
- You can change the defaults in RAW tuning, choosing the appropriate lens scope. Explicit lens overrides and imported profiles remain supported. An exact lens scope takes precedence over common settings, as upstream specifies.
- No custom color matrix, DCP, ISO range or fabricated noise calibration is supplied.

## Experimental modes

Existing vendor controls are opt-in. On direct main ID 0 the two laboratory-verified tags (vivo.control.forceSensorMode and org.codeaurora.qcamera3.sessionParameters.EnableInsensorZoom) use a one-element int[] rather than a scalar. Enabling a tag can destabilize preview or capture. A successful request is not evidence of genuine sensor zoom, higher dynamic range, full resolution or a usable capture. Leave them disabled for normal photography.

Normal-mode high-resolution JPEG requests in the lab returned a 1920-square encoded image instead of their requested dimensions. Maximum resolution pixel mode and full resolution RAW were rejected. Therefore no 50 MP/32 MP claim, forced sensor mode, virtual ISZ preset or max-resolution mode is added.

## Acceptance testing on the phone

1. Install the default debug APK alongside existing installs where possible. Grant normal camera/storage permissions. Verify only the main camera is exposed, including after updating an existing install; check preview, focus, exposure and OIS.
2. Capture single RAW/DNG and RAW MAX on the main lens; inspect output dimensions, orientation, Bayer channels, white/black levels, EXIF and image content. Check close-focus and digital zoom.
3. Compare daylight, backlit scenes, artificial light and night scenes against upstream using the same framing. Look for clipping, ghosting, color casts, excessive smoothing, halos and motion blur. Check repeated bursts for memory/temperature/timeouts.
4. Test the experimental tags only on main, individually, if wanted, and disable again after testing. Compare actual image detail and metadata rather than just request acceptance.
5. With real paired dark/flat-field RAW samples across ISO and a color target, calibrate IMX882 noise and color before claiming optimized accuracy.

The independent laboratory results validate the hardware access path, not the complete Photon processing pipeline. This preset requires real-photo validation on I2405.
