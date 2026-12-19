# Neo 10 Camera Lab

A separate, rootless Camera2 research APK for the iQOO Neo 10 (I2405, vivo). It uses its own application ID and does not alter Photon Camera, system camera packages, or firmware. No network or storage permission is requested.

## Build

From the repository root using Android SDK 36, JDK 17+, and the existing Gradle wrapper:

```sh
./gradlew -p camera-lab :app:assembleDebug :app:lintDebug
```

APK: `camera-lab/app/build/outputs/apk/debug/app-debug.apk`. The branch's **Neo 10 Camera Lab** workflow builds and uploads this APK as an Actions artifact if Actions are enabled for the fork.

## First test sequence

1. Install the debug APK, grant camera permission, and tap Scan camera capabilities.
2. In a bright, non-private scene run **Standard / largest advertised** JPEG and RAW_SENSOR captures on camera ID 0. Repeat for ID 1.
3. Try ID 2, then ID 3 with JPEG. If the logical ID 2 is accessible, try physical routes 2/0 and 2/3 separately. A characteristics lookup success does not imply an open or capture success.
4. Try maximum-resolution Camera2 pixel mode on IDs 0 and 1. If the map is unavailable, record that rejection. Separately enable the experimental full-size checkbox to request the advertised sensor size even if absent from the stream map; test default pixel mode first, then maximum pixel mode. Only I2405 is allowed to perform unadvertised full-size tests. A rejected session is a valid research result; never confuse a larger output with native detail.
5. Export the baseline ZIP before optional vendor tests. Use the two listed vendor keys only if advertised by Camera2; experiment with one parameter at a time and compare to baseline. Do not assume mode index semantics solely from the sensor mode table. No fabricated package IDs or privileged permission bypass.
6. Export the ZIP (report.txt and actual samples) and share it for analysis. Clear local results after exporting when desired.

The lab captures one image without preview or sustained capture; focus/exposure may be immature. It represents API/stream feasibility, not a final photographic quality benchmark. The report logs actual image dimensions, matching image/result timestamps, relevant sensor metadata and vendor results. DNG is attempted for RAW_SENSOR; on encoding rejection raw plane bytes and strides are preserved. RAW10, RAW12 and YUV are preserved as raw plane files, not DNGs. JPEG is saved at requested quality 100. No upscale is performed.

Camera resources close on errors, timeout, cancellation and backgrounding. The test waits up to 20 seconds for open/configuration/delivery; file encoding can take additional time. At least 250 MiB free space is required, with a 600 MiB existing-result limit before new captures.

## Device research notes

The supplied I2405 firmware dumps report physical main ID 0 (IMX882, ordinary 4096x3072, maximum 8192x6144), front ID 1 (GC32E1, ordinary 3264x2448, maximum 6528x4896) and ultrawide HAL ID 3 (GC08A8, 3200x2400). ID 2 advertises logical rear physical IDs 0 and 3. Vendor module slot numbers are not the same as Camera2 IDs. Ordinary output maps lack the maximum-resolution sizes, and the firmware configuration disables full-size QCFA exposure. These observations are not evidence of third-party app access.

## Lab 1.1

Vivo forceSensorMode can use an integer-array Java representation. The lab records the type accepted by the request builder; this is not proof the HAL honored the value. Saved JPEG bounds are decoded independently and a size mismatch is reported. Use **Export report only (TXT)** for quick failure reports or when image ZIP files are too large.
