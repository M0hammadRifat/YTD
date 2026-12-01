# YT Downloader (Android APK — Free, No API)

Powered by `yt-dlp` and `FFmpeg` locally via [youtubedl-android](https://github.com/yausername/youtubedl-android).

## How to Build the APK (Free via GitHub Actions — No PC Needed)

1. Create a free repository on [GitHub](https://github.com/new).
2. Extract `yt_downloader_android.zip` and upload all files (including the `.github/workflows/build-apk.yml` folder) to the `main` branch.
3. Open the **Actions** tab in your GitHub repository -> click **Build Android APK** -> click **Run workflow** (or wait for the automatic run on push).
4. Once finished (~3 minutes), download **YTDownloader-APKs** from the **Artifacts** section.
5. Unzip and install `app-arm64-v8a-debug.apk` on your Android phone (use `app-armeabi-v7a-debug.apk` for older 32-bit devices).

## How to Build in Android Studio (PC)

1. Extract `yt_downloader_android.zip` and open the folder in Android Studio.
2. Wait for Gradle Sync to finish.
3. Click **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**.
