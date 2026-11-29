# PDF Master — Android PDF Conversion & Editing Suite

**PDF Master** is a native Kotlin + Jetpack Compose Android application (`com.musfikur.pdfmaster`) providing 18 real, on-device PDF conversion, organization, optimization, signing, and security tools with zero server uploads.

## Key Features

### 18 Native On-Device PDF Tools
- **Convert**: PDF to Word (`.docx` OOXML with headings, styles & embedded images), Word (`.docx`) to PDF (paragraphs, headings, tables & images), JPG to PDF (with EXIF orientation), PNG to PDF (lossless), PDF to JPG (configurable 100–300 DPI & quality).
- **Organize**: Merge PDF (custom order), Split PDF (ranges or every N pages), Rotate PDF (90°/180°/270°, all or selected pages), Delete PDF Pages, Extract PDF Pages, Reorder PDF Pages.
- **Edit & Optimize**: Compress PDF (embedded image downscaling & JPEG re-encoding + stream compression), Add Watermark (diagonal/center/header/footer, color, opacity & angle), Add Page Numbers (positions & formats), Edit PDF Metadata (title, author, subject, keywords, creator).
- **Security & Sign**: Protect PDF with AES-128 Password & Permissions, Unlock PDF (with explicit authorization confirmation), Sign PDF (interactive touch-drawn signature canvas & visual placement).

### Privacy & Architecture
- **100% On-Device**: Built with `com.tom-roush:pdfbox-android` and a native Kotlin OOXML `.docx` parser/writer. No documents are ever sent to external servers.
- **Zero Broad Storage Permissions**: Uses Android Storage Access Framework (`OpenDocument`, `OpenMultipleDocuments`), Android Photo Picker (`PickMultipleVisualMedia`), `MediaStore.Downloads` (`Downloads/PDF Master`), and `FileProvider` sharing.
- **Zero Password Persistence**: Passwords are held only in memory for the active operation and cleared immediately after processing; they are never stored in Room or logs.
- **Local Persistence**: Room database for Conversion History & Favorite Tools; Jetpack DataStore for Light/Dark/System theme and compression defaults.

## Setup & Requirements
- Android Studio Ladybug / Meerkat or newer
- JDK 11+
- Android SDK 36 (`minSdk = 24`, Android 7.0+ including Android 8.0–16)

## Build Instructions

### Build Debug APK
```bash
gradle :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Run Full Unit & Robolectric Verification Suite
```bash
gradle :app:testDebugUnitTest
```

### Build Signed Release APK / AAB
Configure your upload keystore environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) or use Android Studio's **Build → Generate Signed App Bundle / APK**:
```bash
gradle :app:assembleRelease
# Or Android App Bundle for Google Play:
gradle :app:bundleRelease
```
Output APK: `app/build/outputs/apk/release/app-release.apk`
Output AAB: `app/build/outputs/bundle/release/app-release.aab`
