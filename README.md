# My Browser — Android app

A standalone Android browser starter project with a Chrome-inspired interface.

## Features
- Chromium-based Android System WebView rendering engine
- Search/address bar (Google search for search terms; direct navigation for domain names)
- Multiple tabs and tab switcher
- Back, forward, home, reload
- Bookmarks and local browsing history
- Download Manager handoff
- Find in page, share page, desktop-site toggle
- Google-style home screen and quick links

## Build
1. Install Android Studio (current stable) on a computer.
2. Extract this ZIP.
3. In Android Studio choose **Open** and select the `MyBrowser_Android_App` folder.
4. Allow Gradle sync; use JDK 17 and Android SDK 35.
5. Connect an Android phone with USB debugging enabled, then press Run.
6. To make an APK: **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Important limitations
- This is a source project, not a prebuilt APK. It has not been compiled or device-tested in this environment.
- The rendering engine is Android System WebView, based on Chromium and updated by the Android device. This does not bundle a private Chromium build.
- Downloads are handed to Android Download Manager.
- This is a starter browser, not a security-audited production browser. It does not include password sync, account sync, ad blocking, a password manager, full site-permission controls, or a custom Safe Browsing service.
- Desktop-site mode is a basic user-agent switch and may not work perfectly on every website.
- Browsing history and bookmarks are stored locally in app preferences. No cloud sync is implemented.
