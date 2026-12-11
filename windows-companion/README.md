# Windows Companion Setup

`LaptopKeyAgent` runs on your Windows laptop so the **Laptop Key** Android app can check lock status, wake/unlock, and type via Remote Keyboard over your local Wi-Fi.

## Quick Start

1. Run **PowerShell as Administrator** inside this folder and execute:
   ```powershell
   Set-ExecutionPolicy -Scope Process Bypass
   .\setup-windows.ps1
   ```
   This enables Wake-on-LAN on your network adapter, opens TCP port `8765` in Windows Firewall, creates `config.json`, and prints your **MAC Address**, **Local IP**, and **Pairing Secret**.

2. Start the agent using either:
   - The compiled **`LaptopKeyAgent.exe`** from [GitHub Releases](../../releases), **or**
   - Python 3.9+:
     ```powershell
     python laptop_key_agent.py
     ```

3. Enter the printed **MAC Address**, **Laptop IP**, **Port**, and **Pairing Secret** in **Settings** inside the Android app.

## About Windows Lock Screen (`Win + L`)
Windows isolates `LogonUI.exe` (Secure Desktop) from standard user-mode keyboard injection (`SendInput`). When your display sleeps or shows the lock curtain without requiring sign-in on wake, `Unlock with Fingerprint` wakes and enters the desktop immediately. When fully locked at the password prompt, Wake-on-LAN and display wake still operate, and full keyboard/system control activates as soon as the session is unlocked.
