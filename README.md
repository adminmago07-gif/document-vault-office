# Document Vault (Office version)

Ye friend ki Document Vault app hai, jisme ye cheezein aur jodi gayi hain:
- **PAN card scan:** PAN number, naam, pita ka naam aur DOB nikalta hai.
- **Google Sheet:** Home > "Google Sheet se judein" mein office PIN (DocScan PWA wale Users) se connect karein. Document verify karte waqt **"Save + Google Sheet mein bhejo"** dabayein. Aadhaar ke sirf last 4 digit jaate hain.
- **Sheet search:** Google Sheet screen mein naam, PAN, gaadi no., last 4 Aadhaar se search kar sakte hain.
- **App kholte hi PIN:** pehli baar app kholne par PIN banwati hai, uske baad har baar PIN (ya fingerprint) maangti hai.
- Admin kaam (users banana, Sheet ka link set karna) DocScan PWA ke Admin panel se hi hote hain.

## APK kaise banega (GitHub, free)
1. GitHub par **Private** repo banayein (isme signing key hai).
2. Is folder ki saari files repo mein upload karein. `.github/workflows/build-apk.yml` file bhi zaroor honi chahiye.
3. Actions tab mein build hara (✓) hone par **Releases** se `DocumentVault-vX.apk` download karein.
4. `keystore/` folder ka backup rakhein. Isi se aage ke updates purani app ke upar install honge.

---

# Document Vault

Offline-first Android app for scanning Indian Aadhaar and Vehicle Registration Certificate documents, reviewing OCR results, saving verified values encrypted on-device, building reusable form templates, and optionally filling Android forms through the official Autofill Framework.

Use this app only for documents you own or are authorized to process. OCR does not establish that a document is genuine. The app never submits a form automatically.

## What is included

- Kotlin, Jetpack Compose, Material 3, MVVM-style ViewModels, Hilt, Navigation Compose, Coroutines and Flow.
- CameraX capture with brightness, glare and sharpness checks, a manual capture fallback, and optional ML Kit document scanning for crop/rotation cleanup.
- On-device ML Kit text recognition for Latin and Devanagari, document classification, Aadhaar and RC parsers, field validation, and line-level OCR confidence.
- Review and correction screen. OCR drafts remain unverified until the user chooses **Save Verified Information**. Form filling and Autofill only use verified documents.
- Room storage. Extracted fields, document titles, profile names and settings are encrypted with Android Keystore-backed AES-GCM before persistence. Original images are encrypted in app-private storage.
- Optional PIN/app lock, biometric/device-authentication gates for revealing Aadhaar, screenshot protection, explicit clipboard copy with a warning, and per-type/all-data deletion.
- Encrypted password-protected backup/import. Backup files encrypt the extracted records and original images using PBKDF2-HMAC-SHA256 and AES-GCM; images are re-encrypted with the local Keystore key when imported.
- Optional Android Autofill Service. It provides verified values only for the profile selected in Settings, only when Android requests them, and offers separate datasets for vehicles in that profile.
- Synthetic parser samples and unit, instrumentation, and Compose UI tests. No real Aadhaar or RC data is included.

## Open in Android Studio

1. Install Android Studio with JDK 17 or newer, Android SDK Platform 37, and Build Tools 36.0.0.
2. Open the `DocumentVault` directory (the folder containing `settings.gradle.kts`).
3. Let Gradle sync and download its pinned dependencies. The wrapper uses Gradle 9.6.1; the project uses Android Gradle Plugin 9.4.1 and AGP's built-in Kotlin support.
4. If Android Studio does not find the SDK, install API 37 in **Tools → SDK Manager**, or set `sdk.dir` in a local `local.properties` file. Do not commit that machine-specific file.
5. Select a physical device or emulator. Camera capture, biometrics and Autofill are best tested on a physical Android device.

## Build and install

From the `DocumentVault` project directory in PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

The debug APK is written to `app\build\outputs\apk\debug\app-debug.apk`. To install through Android Studio, enable **Developer options → USB debugging**, connect a phone, select it, and press **Run**. The debug build uses application ID `com.example.documentvault.debug`.

The project targets Java 17 bytecode. Android Gradle Plugin 9.4 supports API 37, Gradle 9.6 and JDK 17; see the [AGP 9.4 compatibility notes](https://developer.android.com/build/releases/agp-9-4-0-release-notes).

## First use

1. Optionally set a PIN in **Settings** and enable app lock.
2. Choose **Scan Aadhaar** or **Scan RC**. The camera classifies the captured document; use **Smart Scan** for ML Kit crop and perspective cleanup when available.
3. Review the image, run OCR, correct uncertain values and select **Save Verified Information**.
4. Create a form template, choose a profile and (if needed) a vehicle, deselect fields you do not want, and review the prepared values.
5. The app never presses a destination form's Submit button.

Confidence scores come from ML Kit line confidence where available, capped by parser validation confidence. If the recognizer does not provide line confidence, the field receives a conservative fallback and should be reviewed. High-confidence and manual-confirmation thresholds are adjustable in Settings.

## Android Autofill Service

The service requires Android 8.0 or newer and does not request Accessibility permission. Enable it in **Settings → System → Languages & input / Autofill → Autofill service → Document Vault**. OEM menu names vary. **Enable Autofill Service** in the app opens Android's service picker.

Choose the profile used for Autofill in Document Vault Settings. The service offers values only from verified documents in that profile. Android asks the user to select an offered dataset; the app does not upload form contents or submit forms.

## Tests

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest
```

The first command runs parser, Verhoeff, date-normalization and field-mapping unit tests. The second needs an Android device or emulator and runs Room, Keystore/password-encryption and Compose home-screen tests. Test values are synthetic.

## Privacy and permissions

- The manifest requests CAMERA only; it does not declare INTERNET, contacts, SMS, call logs, location, microphone or Accessibility permissions.
- OCR and field extraction run on-device. The core CameraX capture path works without a cloud server; Smart Scan is an optional Google Play services feature.
- No analytics or document upload is included. Database backups are disabled at the Android app level.
- Aadhaar is masked by default. Device authentication before revealing sensitive values is enabled by default and can be changed in Settings; copying remains explicit and shows a warning. Sensitive screens can block screenshots.
- **Delete Aadhaar Data**, **Delete RC Data**, and **Delete All Data** are in Settings. The verification screen can delete the encrypted original image while retaining verified extracted fields.

## Current limitations

- The manual CameraX path uses a positioning frame and image-quality heuristics. It does not implement general-purpose document-edge detection or perspective correction; use Smart Scan when available.
- Aadhaar and RC layouts vary. Parsers are conservative pattern/label extractors, and every result requires user review. They are not official document validators.
- Autofill field matching depends on the target app or web page exposing useful Android Autofill hints or labels. It cannot reliably fill every website.
- The source needs a device/security review, authorized OCR accuracy benchmarking, accessibility and OEM testing, and release-signing checks before public distribution.

## Build verification in the generation environment

The Gradle wrapper and project configuration were evaluated, but this environment has no Android SDK installation. The APK and Android tests could not be compiled or run here. Install Android SDK Platform 37 and Build Tools 36.0.0 in Android Studio, then run the commands above for authoritative build and device verification.
