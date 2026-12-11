# Windows Companion Setup

`LaptopKeyAgent.exe` + `LaptopKeyCredProvider.dll` enable full remote control of your Windows laptop from the **Laptop Key** Android app:
- **Real `Win + L` Lock Screen Unlock** (both via **Unlock with Fingerprint** and via typing your password in **Mobile Keyboard**)
- **Touchpad Mouse & Clicks** (real-time cursor movement over UDP, Left Click, Right Click, Two-finger Scroll)
- **Remote Keyboard & System Controls**

## Quick Start

1. Extract `LaptopKey-Windows-Companion.zip` on your Windows laptop.
2. Open **PowerShell as Administrator** inside that folder and run:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass -Force; .\setup-windows.ps1
   ```
   This:
   - Enables Wake-on-LAN on your active network adapter
   - Opens TCP & UDP port `8765` in Windows Firewall
   - Installs `LaptopKeyCredProvider.dll` into `C:\Windows\System32\` for real `Win+L` unlock
   - Prints your **MAC Address**, **Laptop IP**, **Port**, **Pairing Secret**, and **Windows Username**
3. Double-click **`LaptopKeyAgent.exe`** (or run `.\LaptopKeyAgent.exe`) and keep it running.
4. In the Android app **Settings**, enter the printed values plus your **Windows Account Password** *(use your account password, not Windows Hello PIN)*.

## Uninstall Credential Provider
If you ever want to remove `LaptopKeyCredProvider.dll`, run `.\uninstall-cred-provider.ps1` as Administrator.
