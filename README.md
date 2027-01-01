# Swipe Assistant (Android source project)

This is a small Android Studio project for a **user-triggered, one-swipe-at-a-time** accessibility prototype.

## What it does
- Opens as a normal Android app.
- Lets you enable its Accessibility Service in Android Settings.
- Each press of **Swipe Right Once** issues exactly one rightward swipe gesture.
- It does not open Tinder, inspect profiles, run in the background, repeat, or swipe unattended.

## Build an APK without installing Android Studio on your phone
This project includes a GitHub Actions workflow at `.github/workflows/build-apk.yml`.

1. On a computer or phone browser, create a GitHub account if you do not already have one.
2. Create a new GitHub repository.
3. Upload the contents of this ZIP into the repository (the `.github/workflows/build-apk.yml` file must be included).
4. Open the repository's **Actions** tab and select **Build Android APK**. Tap **Run workflow** if it has not started automatically.
5. When the run finishes, open it and download the artifact named `swipe-assistant-debug-apk`.
6. Extract the artifact ZIP; it contains `app-debug.apk`. Transfer it to your Android phone and install it. Android may ask you to allow installation from that source.

## Build locally
1. Open this folder in Android Studio on a computer.
2. Allow Gradle sync to complete and install Android SDK Platform 35 if prompted.
3. Select **Build > Build APK(s)**.
4. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## Important
- This is source code plus a cloud-build workflow, not a prebuilt APK.
- The cloud workflow requires you to upload the source to your own GitHub repository and start the build; I cannot sign in to or operate your GitHub account from this chat.
- Android accessibility gestures are screen-coordinate based and may not align perfectly across screen layouts.
- The app is deliberately manual: one explicit button press causes one gesture.
- Review Tinder's Terms and account policies before using third-party automation. Use at your own risk.
