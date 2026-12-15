# QuestBridge

Android 11–16 APK for Meta Quest 3 firmware downloads and recovery sideload installation.

## Firmware flow

- Loads Quest 3 OTA archive entries and selects the newest package by default.
- Downloads the ZIP with percentage and remaining-time display, then verifies the archive SHA-256.
- Lists downloaded ZIPs, lets the user delete them, and provides a **Quest'e kur** action.
- Sends the selected ZIP to a connected Quest in Recovery ADB sideload mode over USB OTG, with transfer progress.
- Removes the old screen-capture feature and its screen-recording permission request.

## Install requirements

1. Download the Quest 3 ZIP in the app.
2. Turn the headset fully off. Hold Power + Volume Down to open Recovery.
3. Select **Sideload update** / **Apply update from ADB**.
4. Connect the Quest to the Android phone as the USB host using a data-capable USB-C OTG cable or adapter.
5. In the app, choose the downloaded ZIP, scan for the Quest, approve Android's USB device-access prompt, then tap **Quest'e sistemi kur**.

The archive identifies these OTA rows as incremental. The headset's Recovery verifies and may reject a package that does not match its current build. This manual ADB route is outside Meta's official update tool; back up important data and keep the cable connected while transferring. Meta's official software update page remains available in the app.

This build is focused on firmware download and USB recovery installation. It does not capture the Quest or use the phone screen.

## Build

Open the project in Android Studio, sync Gradle, then choose **Build > Build APK(s)**. Min SDK is 30; compile and target SDKs are 36.
