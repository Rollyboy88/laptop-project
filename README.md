# Laptop Key

Control and unlock your Windows laptop directly from your Android phone over local Wi-Fi.

## Features

- **Dark Neon UI** built in Jetpack Compose matching the `Laptop Key` design (`Power On`, `Unlock with Fingerprint`, `Keyboard`, and live `Locked / Unlocked / Offline / Waking` status card).
- **Power On (Wake-on-LAN)**: Sends UDP Magic Packets (ports `9` and `7` across global, subnet, and direct targets) to wake or power on your laptop.
- **Unlock with Fingerprint**: Uses native Android `BiometricPrompt` before dispatching an encrypted (`HMAC-SHA256` + keystream) LAN unlock command to your Windows companion.
- **Remote Keyboard & System Controls**: Send text, arrow keys, `Enter`, `Backspace`, `Esc`, `Alt+Tab`, `Vol +/-/Mute`, `Lock Screen (Win+L)`, and `Sleep`.
- **Android Keystore Protection**: Pairing secret and optional credentials are encrypted at rest with `AES-256-GCM` in `AndroidKeyStore`.
- **GitHub Actions CI/CD**: Automatically compiles Android `LaptopKey-release.apk`, `LaptopKey-debug.apk`, and Windows `LaptopKeyAgent.exe` on every push.

## Download APK & Windows Companion

Go to the [**Releases**](https://github.com/Rollyboy88/laptop-project/releases) page (or **Actions** tab artifacts) to download:
- `LaptopKey-release.apk` — Install on your Android phone.
- `LaptopKeyAgent.exe` + `setup-windows.ps1` — Run on your Windows laptop.

## Quick Setup

1. **Windows Laptop**:
   - Extract `LaptopKey-Windows-Companion.zip` (or use the `windows-companion/` folder).
   - Open PowerShell as **Administrator** and run `.\setup-windows.ps1` to enable Wake-on-LAN, open port `8765`, and print your **MAC Address**, **Local IP**, and **Pairing Secret**.
   - Launch `LaptopKeyAgent.exe` (or `python laptop_key_agent.py`).
2. **Android Phone**:
   - Install `LaptopKey-release.apk`.
   - Tap the **Settings** gear icon (top right) and enter your **MAC Address**, **Laptop IP**, **Port (`8765`)**, and **Pairing Secret**.
   - Tap **Test Companion Connection** and save!
