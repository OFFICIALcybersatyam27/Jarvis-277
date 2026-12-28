# JARVIS Android — OFFICIAL_cyber_satyam27

A Kotlin + Jetpack Compose Android assistant project.

## Included
- Gemini-powered chat, voice input/output, local SQLite memory.
- Owner profile and developer credit: **OFFICIAL_cyber_satyam27**.
- Futuristic owner portrait in `app/src/main/res/drawable-nodpi/jarvis_avatar.png`.
- `Character` screen with a real-time rotating OpenGL ES viewer loading `app/src/main/assets/assistant_character.stl`.
- Android phone launcher and Android TV launcher entry point.
- GitHub Actions workflow to build a debug APK.

## 3D character note
The supplied STL is included as a separate 3D mesh and displayed in the Character screen. The supplied portrait is used as the JARVIS owner avatar. The mesh has not been face-mapped or rigged to the portrait; STL files do not contain a skeleton/animation rig.

## Build
Requires JDK 17, Android SDK 35 and Gradle 8.9:
`gradle assembleDebug`

APK output:
`app/build/outputs/apk/debug/app-debug.apk`

Or push the project to GitHub, then open **Actions → Build APK**. Download the `JARVIS` artifact when the workflow succeeds.

## Security
Do not commit API keys. Add your Gemini API key locally in JARVIS Settings after installation. The app currently sends prompts and configured profile/memory context to Google Gemini as described in the original source.
