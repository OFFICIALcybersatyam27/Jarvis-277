# Build JARVIS APK

## GitHub Actions
1. Create a GitHub repository.
2. Upload the contents of this folder, including `.github/workflows/build.yml`.
3. Open **Actions → Build APK**. Run the workflow manually or push a commit.
4. After success, open the workflow run and download the `JARVIS` artifact.

## Android Studio
Open this folder as an Android project, sync Gradle, then choose **Build → Build APK(s)**.

The output is `app/build/outputs/apk/debug/app-debug.apk`.

This project has not been compiled in this environment because an Android SDK and Gradle installation are not available here.