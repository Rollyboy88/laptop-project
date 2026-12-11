#!/usr/bin/env python3
"""
Laptop Key - Windows Companion Agent
Zero external dependencies (Python 3.9+ stdlib only).
Provides authenticated, encrypted LAN control (TCP HTTP + fast UDP):
- Live Lock/Unlock status detection
- Real Windows Lock Screen (Win+L) unlock via LaptopKeyCredProvider Named Pipe
- Smooth Mouse Touchpad (move, left/right click, double click, scroll)
- Remote Keyboard & Media/System hotkeys (Win32 SendInput)
- Display wake, LockWorkStation, Sleep
"""

from __future__ import annotations

import base64
import ctypes
from ctypes import wintypes
import hashlib
import hmac
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import secrets
import socket
import struct
import subprocess
import sys
import threading
import time
from typing import Any


APP_DIR = Path(sys.executable).parent if getattr(sys, "frozen", False) else Path(__file__).resolve().parent
CONFIG_PATH = APP_DIR / "config.json"
CRED_PIPE_NAME = r"\\.\pipe\LaptopKeyCredPipe"
MAGIC_UNLOCK = 0x4C4B554E  # 'LKUN'
MAGIC_ACK = 0x4C4B4143     # 'LKAC'
MAX_CLOCK_SKEW_SECONDS = 120

_SEEN_NONCES: dict[str, float] = {}
_NONCE_LOCK = threading.Lock()


# ---------------------------------------------------------------------------
# Encrypt-then-MAC (matches Android CompanionClient.kt byte-for-byte)
# ---------------------------------------------------------------------------

def _derive_keys(secret: str) -> tuple[bytes, bytes]:
    enc_key = hashlib.sha256(f"enc:{secret}".encode("utf-8")).digest()
    mac_key = hashlib.sha256(f"mac:{secret}".encode("utf-8")).digest()
    return enc_key, mac_key


def _keystream(enc_key: bytes, nonce: bytes, length: int) -> bytes:
    out = bytearray()
    counter = 0
    while len(out) < length:
        block = hmac.new(enc_key, nonce + struct.pack(">I", counter), hashlib.sha256).digest()
        out.extend(block)
        counter += 1
    return bytes(out[:length])


def decrypt_envelope(envelope: dict[str, Any], secret: str) -> dict[str, Any]:
    nonce_hex = str(envelope.get("nonce", ""))
    ct_b64 = str(envelope.get("ct", ""))
    tag_hex = str(envelope.get("tag", ""))
    if len(nonce_hex) != 32 or not ct_b64 or len(tag_hex) != 64:
        raise ValueError("Malformed envelope")

    nonce = bytes.fromhex(nonce_hex)
    ct = base64.b64decode(ct_b64)
    tag = bytes.fromhex(tag_hex)

    enc_key, mac_key = _derive_keys(secret)
    expected_tag = hmac.new(mac_key, nonce + ct, hashlib.sha256).digest()
    if not hmac.compare_digest(tag, expected_tag):
        raise ValueError("Invalid pairing secret or MAC mismatch")

    now = time.time()
    with _NONCE_LOCK:
        expired = [k for k, ts in _SEEN_NONCES.items() if now - ts > MAX_CLOCK_SKEW_SECONDS]
        for k in expired:
            del _SEEN_NONCES[k]
        if nonce_hex in _SEEN_NONCES:
            raise ValueError("Replay detected")
        _SEEN_NONCES[nonce_hex] = now

    stream = _keystream(enc_key, nonce, len(ct))
    plain = bytes(b ^ k for b, k in zip(ct, stream))
    payload = json.loads(plain.decode("utf-8"))

    ts = float(payload.get("ts", 0))
    if abs(now - ts) > MAX_CLOCK_SKEW_SECONDS:
        raise ValueError("Timestamp outside allowed window (check phone/PC clock)")
    return payload


def encrypt_envelope(payload: dict[str, Any], secret: str) -> dict[str, str]:
    plain = json.dumps(payload, separators=(",", ":")).encode("utf-8")
    nonce = secrets.token_bytes(16)
    enc_key, mac_key = _derive_keys(secret)
    stream = _keystream(enc_key, nonce, len(plain))
    ct = bytes(b ^ k for b, k in zip(plain, stream))
    tag = hmac.new(mac_key, nonce + ct, hashlib.sha256).digest()
    return {
        "nonce": nonce.hex(),
        "ct": base64.b64encode(ct).decode("ascii"),
        "tag": tag.hex(),
    }


# ---------------------------------------------------------------------------
# Windows Win32 Helpers
# ---------------------------------------------------------------------------

IS_WINDOWS = sys.platform == "win32"

if IS_WINDOWS:
    user32 = ctypes.WinDLL("user32", use_last_error=True)
    kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
    secur32 = ctypes.WinDLL("secur32", use_last_error=True)

    INPUT_MOUSE = 0
    INPUT_KEYBOARD = 1

    MOUSEEVENTF_MOVE = 0x0001
    MOUSEEVENTF_LEFTDOWN = 0x0002
    MOUSEEVENTF_LEFTUP = 0x0004
    MOUSEEVENTF_RIGHTDOWN = 0x0008
    MOUSEEVENTF_RIGHTUP = 0x0010
    MOUSEEVENTF_MIDDLEDOWN = 0x0020
    MOUSEEVENTF_MIDDLEUP = 0x0040
    MOUSEEVENTF_WHEEL = 0x0800

    KEYEVENTF_KEYUP = 0x0002
    KEYEVENTF_UNICODE = 0x0004

    WM_SYSCOMMAND = 0x0112
    SC_MONITORPOWER = 0xF170
    HWND_BROADCAST = 0xFFFF

    GENERIC_READ = 0x80000000
    GENERIC_WRITE = 0x40000000
    OPEN_EXISTING = 3
    INVALID_HANDLE_VALUE = ctypes.c_void_p(-1).value

    ULONG_PTR = ctypes.POINTER(ctypes.c_ulong)

    class MOUSEINPUT(ctypes.Structure):
        _fields_ = [
            ("dx", wintypes.LONG),
            ("dy", wintypes.LONG),
            ("mouseData", wintypes.DWORD),
            ("dwFlags", wintypes.DWORD),
            ("time", wintypes.DWORD),
            ("dwExtraInfo", ULONG_PTR),
        ]

    class KEYBDINPUT(ctypes.Structure):
        _fields_ = [
            ("wVk", wintypes.WORD),
            ("wScan", wintypes.WORD),
            ("dwFlags", wintypes.DWORD),
            ("time", wintypes.DWORD),
            ("dwExtraInfo", ULONG_PTR),
        ]

    class HARDWAREINPUT(ctypes.Structure):
        _fields_ = [
            ("uMsg", wintypes.DWORD),
            ("wParamL", wintypes.WORD),
            ("wParamH", wintypes.WORD),
        ]

    class _INPUT_UNION(ctypes.Union):
        _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT), ("hi", HARDWAREINPUT)]

    class INPUT(ctypes.Structure):
        _fields_ = [("type", wintypes.DWORD), ("union", _INPUT_UNION)]

    VK_MAP = {
        "ENTER": 0x0D,
        "BACKSPACE": 0x08,
        "ESC": 0x1B,
        "TAB": 0x09,
        "SPACE": 0x20,
        "LEFT": 0x25,
        "UP": 0x26,
        "RIGHT": 0x27,
        "DOWN": 0x28,
        "VOL_MUTE": 0xAD,
        "VOL_DOWN": 0xAE,
        "VOL_UP": 0xAF,
    }

    kernel32.CreateFileW.restype = wintypes.HANDLE
    kernel32.CreateFileW.argtypes = [
        wintypes.LPCWSTR,
        wintypes.DWORD,
        wintypes.DWORD,
        ctypes.c_void_p,
        wintypes.DWORD,
        wintypes.DWORD,
        wintypes.HANDLE,
    ]


def get_default_windows_username() -> str:
    if not IS_WINDOWS:
        return os.environ.get("USER", "user")
    try:
        buf = ctypes.create_unicode_buffer(256)
        size = wintypes.DWORD(256)
        if secur32.GetUserNameExW(2, buf, ctypes.byref(size)):
            return buf.value
    except Exception:
        pass
    domain = os.environ.get("USERDOMAIN", ".")
    user = os.environ.get("USERNAME", "")
    return f"{domain}\\{user}" if user else ""


def is_workstation_locked() -> bool:
    if not IS_WINDOWS:
        return False
    try:
        out = subprocess.check_output(
            ["tasklist", "/FI", "IMAGENAME eq LogonUI.exe", "/NH"],
            creationflags=0x08000000,
            text=True,
            timeout=2,
        )
        if "LogonUI.exe" in out:
            return True
    except Exception:
        pass

    DESKTOP_SWITCHDESKTOP = 0x0100
    h_desk = user32.OpenInputDesktop(0, False, DESKTOP_SWITCHDESKTOP)
    if not h_desk:
        return True
    user32.CloseDesktop(h_desk)
    return False


def wake_display() -> None:
    if not IS_WINDOWS:
        return
    user32.PostMessageW(HWND_BROADCAST, WM_SYSCOMMAND, SC_MONITORPOWER, -1)
    send_mouse_move(1, 0)
    send_mouse_move(-1, 0)


def send_mouse_move(dx: int, dy: int) -> None:
    if not IS_WINDOWS:
        return
    inp = INPUT(type=INPUT_MOUSE)
    inp.union.mi = MOUSEINPUT(
        dx=int(dx), dy=int(dy), mouseData=0, dwFlags=MOUSEEVENTF_MOVE, time=0, dwExtraInfo=None
    )
    user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))


def send_mouse_click(button: str = "left", double: bool = False) -> None:
    if not IS_WINDOWS:
        return
    btn = button.lower().strip()
    if btn == "right":
        down_flag, up_flag = MOUSEEVENTF_RIGHTDOWN, MOUSEEVENTF_RIGHTUP
    elif btn == "middle":
        down_flag, up_flag = MOUSEEVENTF_MIDDLEDOWN, MOUSEEVENTF_MIDDLEUP
    else:
        down_flag, up_flag = MOUSEEVENTF_LEFTDOWN, MOUSEEVENTF_LEFTUP

    clicks = 2 if double else 1
    for _ in range(clicks):
        d = INPUT(type=INPUT_MOUSE)
        d.union.mi = MOUSEINPUT(dx=0, dy=0, mouseData=0, dwFlags=down_flag, time=0, dwExtraInfo=None)
        u = INPUT(type=INPUT_MOUSE)
        u.union.mi = MOUSEINPUT(dx=0, dy=0, mouseData=0, dwFlags=up_flag, time=0, dwExtraInfo=None)
        arr = (INPUT * 2)(d, u)
        user32.SendInput(2, arr, ctypes.sizeof(INPUT))


def send_mouse_scroll(delta: int) -> None:
    if not IS_WINDOWS:
        return
    inp = INPUT(type=INPUT_MOUSE)
    inp.union.mi = MOUSEINPUT(
        dx=0,
        dy=0,
        mouseData=ctypes.c_uint32(int(delta)).value,
        dwFlags=MOUSEEVENTF_WHEEL,
        time=0,
        dwExtraInfo=None,
    )
    user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))


def _send_vk(vk: int, key_up: bool = False) -> None:
    flags = KEYEVENTF_KEYUP if key_up else 0
    inp = INPUT(type=INPUT_KEYBOARD)
    inp.union.ki = KEYBDINPUT(wVk=vk, wScan=0, dwFlags=flags, time=0, dwExtraInfo=None)
    user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))


def send_key_combo(vk_codes: list[int]) -> None:
    if not IS_WINDOWS:
        return
    for vk in vk_codes:
        _send_vk(vk, key_up=False)
    for vk in reversed(vk_codes):
        _send_vk(vk, key_up=True)


def send_unicode_text(text: str) -> None:
    if not IS_WINDOWS:
        return
    for ch in text:
        if ch == "\n":
            send_key_combo([0x0D])
            continue
        code = ord(ch)
        down = INPUT(type=INPUT_KEYBOARD)
        down.union.ki = KEYBDINPUT(wVk=0, wScan=code, dwFlags=KEYEVENTF_UNICODE, time=0, dwExtraInfo=None)
        up = INPUT(type=INPUT_KEYBOARD)
        up.union.ki = KEYBDINPUT(
            wVk=0, wScan=code, dwFlags=KEYEVENTF_UNICODE | KEYEVENTF_KEYUP, time=0, dwExtraInfo=None
        )
        arr = (INPUT * 2)(down, up)
        user32.SendInput(2, arr, ctypes.sizeof(INPUT))


def _encode_wchar_array(text: str, count: int = 256) -> bytes:
    trimmed = text[: count - 1]
    raw = trimmed.encode("utf-16-le")
    total = count * 2
    return raw.ljust(total, b"\x00")[:total]


def send_to_credential_provider(username: str, password: str) -> tuple[bool, str]:
    if not IS_WINDOWS:
        return False, "Credential Provider only runs on Windows"

    packet = (
        struct.pack("<I", MAGIC_UNLOCK)
        + _encode_wchar_array(username, 256)
        + _encode_wchar_array(password, 256)
    )

    h_pipe = kernel32.CreateFileW(
        CRED_PIPE_NAME,
        GENERIC_READ | GENERIC_WRITE,
        0,
        None,
        OPEN_EXISTING,
        0,
        None,
    )
    if h_pipe == INVALID_HANDLE_VALUE or not h_pipe:
        err = ctypes.get_last_error()
        if err == 2:
            return False, "Credential Provider pipe not active (run setup-windows.ps1 as Admin to install DLL)."
        return False, f"Failed to open Credential Provider pipe (Win32 error {err})"

    try:
        written = wintypes.DWORD(0)
        ok = kernel32.WriteFile(h_pipe, packet, len(packet), ctypes.byref(written), None)
        if not ok or written.value != len(packet):
            return False, f"Pipe write failed (Win32 error {ctypes.get_last_error()})"

        ack_buf = ctypes.create_string_buffer(8)
        read_bytes = wintypes.DWORD(0)
        kernel32.ReadFile(h_pipe, ack_buf, 8, ctypes.byref(read_bytes), None)
        if read_bytes.value == 8:
            magic, accepted = struct.unpack("<II", ack_buf.raw)
            if magic == MAGIC_ACK and accepted == 1:
                return True, "Queued to Windows LogonUI"
        return True, "Sent to Credential Provider"
    finally:
        kernel32.CloseHandle(h_pipe)


def handle_key_action(key_name: str) -> tuple[bool, str, bool | None]:
    key_name = key_name.upper().strip()
    if key_name == "LOCK":
        if IS_WINDOWS:
            user32.LockWorkStation()
        return True, "Laptop locked", True

    if key_name == "SLEEP":
        if IS_WINDOWS:
            ctypes.windll.powrprof.SetSuspendState(0, 1, 0)
        return True, "Sleep command sent", None

    if key_name == "ALT_TAB":
        send_key_combo([0x12, 0x09])
        return True, "Sent Alt+Tab", None

    if IS_WINDOWS and key_name in VK_MAP:
        send_key_combo([VK_MAP[key_name]])
        return True, f"Sent {key_name}", None

    if not IS_WINDOWS:
        return True, f"[Non-Windows Dry-Run] Key {key_name}", None

    return False, f"Unknown key: {key_name}", None


def handle_unlock_action(username: str, password: str) -> tuple[bool, str, bool]:
    wake_display()
    locked = is_workstation_locked()
    if not locked:
        return True, "Laptop is awake and unlocked!", False

    if not password:
        send_key_combo([0x20])
        time.sleep(0.35)
        if not is_workstation_locked():
            return True, "Display woken & unlocked!", False
        return (
            False,
            "Laptop is locked. Enter Windows Password in Settings (or type password in Keyboard) to unlock.",
            True,
        )

    effective_user = username.strip() or get_default_windows_username()
    sent, pipe_msg = send_to_credential_provider(effective_user, password)
    if not sent:
        return False, pipe_msg, True

    for _ in range(14):
        time.sleep(0.25)
        if not is_workstation_locked():
            return True, "Laptop unlocked!", False

    return (
        False,
        f"Unlock attempted for {effective_user}, but Windows stayed locked. "
        "Verify Windows Username & Account Password (use account password, not Windows Hello PIN).",
        True,
    )


def dispatch_action(payload: dict[str, Any]) -> dict[str, Any]:
    action = str(payload.get("action", "")).lower().strip()
    if action == "status":
        return {
            "ok": True,
            "locked": is_workstation_locked(),
            "hostname": socket.gethostname(),
            "username": get_default_windows_username(),
            "message": "Online",
        }
    if action == "unlock":
        ok, msg, locked = handle_unlock_action(
            str(payload.get("username", "")),
            str(payload.get("password", "")),
        )
        return {"ok": ok, "locked": locked, "message": msg}
    if action == "type":
        text = str(payload.get("text", ""))
        send_unicode_text(text)
        return {"ok": True, "message": f"Typed {len(text)} character(s)"}
    if action == "key":
        ok, msg, locked = handle_key_action(str(payload.get("key", "")))
        resp: dict[str, Any] = {"ok": ok, "message": msg}
        if locked is not None:
            resp["locked"] = locked
        return resp
    if action == "mouse_move":
        dx = int(round(float(payload.get("dx", 0))))
        dy = int(round(float(payload.get("dy", 0))))
        send_mouse_move(dx, dy)
        return {"ok": True, "message": "Moved"}
    if action == "mouse_click":
        btn = str(payload.get("button", "left"))
        double = bool(payload.get("double", False))
        send_mouse_click(btn, double)
        return {"ok": True, "message": f"{btn.title()} click"}
    if action == "mouse_scroll":
        dy = int(round(float(payload.get("dy", 0))))
        send_mouse_scroll(dy)
        return {"ok": True, "message": "Scrolled"}
    return {"ok": False, "message": f"Unsupported action: {action}"}


# ---------------------------------------------------------------------------
# Config, UDP Mouse Server & HTTP Server
# ---------------------------------------------------------------------------

def load_or_create_config() -> dict[str, Any]:
    env_secret = os.environ.get("LAPTOP_KEY_SECRET", "").strip()
    env_port = os.environ.get("LAPTOP_KEY_PORT", "").strip()

    if CONFIG_PATH.exists():
        cfg = json.loads(CONFIG_PATH.read_text(encoding="utf-8-sig"))
    else:
        cfg = {
            "port": 8765,
            "secret": secrets.token_hex(16),
        }
        CONFIG_PATH.write_text(json.dumps(cfg, indent=2), encoding="utf-8")

    if env_secret:
        cfg["secret"] = env_secret
    if env_port.isdigit():
        cfg["port"] = int(env_port)
    return cfg


def get_local_ip() -> str:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            return s.getsockname()[0]
    except Exception:
        return "127.0.0.1"


def start_udp_listener(port: int, secret: str) -> None:
    def _loop() -> None:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.bind(("0.0.0.0", port))
        while True:
            try:
                data, _ = sock.recvfrom(4096)
                envelope = json.loads(data.decode("utf-8"))
                payload = decrypt_envelope(envelope, secret)
                dispatch_action(payload)
            except Exception:
                pass

    t = threading.Thread(target=_loop, daemon=True)
    t.start()


def make_handler(secret: str):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, format: str, *args: Any) -> None:
            print(f"[{time.strftime('%H:%M:%S')}] {self.client_address[0]} - {format % args}")

        def _send_json(self, code: int, data: dict[str, Any]) -> None:
            body = json.dumps(data).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_POST(self) -> None:
            if self.path != "/api/command":
                self._send_json(404, {"ok": False, "message": "Not found"})
                return

            length = int(self.headers.get("Content-Length", "0"))
            if length <= 0 or length > 65536:
                self._send_json(400, {"ok": False, "message": "Invalid body size"})
                return

            try:
                raw = self.rfile.read(length)
                envelope = json.loads(raw.decode("utf-8"))
                payload = decrypt_envelope(envelope, secret)
            except Exception as exc:
                self._send_json(401, {"ok": False, "message": str(exc)})
                return

            resp = dispatch_action(payload)
            self._send_json(200, encrypt_envelope(resp, secret))

    return Handler


def main() -> None:
    cfg = load_or_create_config()
    port = int(cfg.get("port", 8765))
    secret = str(cfg.get("secret", ""))
    local_ip = get_local_ip()

    print("=" * 60)
    print("  Laptop Key - Windows Companion Agent")
    print("=" * 60)
    print(f"  Hostname       : {socket.gethostname()}")
    print(f"  Windows User   : {get_default_windows_username()}")
    print(f"  Local IP       : {local_ip}")
    print(f"  TCP/UDP Port   : {port}")
    print(f"  Pairing Secret : {secret}")
    print(f"  Config File    : {CONFIG_PATH}")
    print("=" * 60)
    print("  Waiting for encrypted commands from Laptop Key Android app...")

    start_udp_listener(port, secret)
    server = ThreadingHTTPServer(("0.0.0.0", port), make_handler(secret))
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nShutting down Laptop Key Agent...")
        server.shutdown()


if __name__ == "__main__":
    main()
