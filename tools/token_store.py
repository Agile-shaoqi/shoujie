#!/usr/bin/env python3
"""Windows DPAPI-backed storage for the GitHub release token.

The token is encrypted with CryptProtectData for the current Windows user and
kept under %LOCALAPPDATA%\\ShoujieRelease. It never touches the repository or
a plaintext file. Set SHOUJIE_TOKEN_STORE only in tests to redirect the file.
"""

import ctypes
import os
from pathlib import Path


_CRYPTPROTECT_UI_FORBIDDEN = 0x01
_ENTROPY = b"shoujie-release-github-token-v1"
_MAGIC = b"SJDPAPI1\n"


class TokenStoreError(RuntimeError):
    pass


class _DataBlob(ctypes.Structure):
    _fields_ = [("cbData", ctypes.c_uint32), ("pbData", ctypes.c_void_p)]


def token_path():
    override = os.environ.get("SHOUJIE_TOKEN_STORE", "").strip()
    if override:
        return Path(override)
    base = os.environ.get("LOCALAPPDATA")
    root = Path(base) if base else Path.home() / "AppData" / "Local"
    return root / "ShoujieRelease" / "github_token.dpapi"


def _windows_api():
    if os.name != "nt":
        raise TokenStoreError("DPAPI token storage is only available on Windows")
    try:
        crypt32 = ctypes.WinDLL("crypt32", use_last_error=True)
        kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
    except (AttributeError, OSError) as exc:
        raise TokenStoreError("Windows DPAPI is unavailable: " + str(exc))
    crypt32.CryptProtectData.argtypes = [
        ctypes.POINTER(_DataBlob),
        ctypes.c_wchar_p,
        ctypes.POINTER(_DataBlob),
        ctypes.c_void_p,
        ctypes.c_void_p,
        ctypes.c_uint32,
        ctypes.POINTER(_DataBlob),
    ]
    crypt32.CryptProtectData.restype = ctypes.c_int
    crypt32.CryptUnprotectData.argtypes = [
        ctypes.POINTER(_DataBlob),
        ctypes.POINTER(ctypes.c_wchar_p),
        ctypes.POINTER(_DataBlob),
        ctypes.c_void_p,
        ctypes.c_void_p,
        ctypes.c_uint32,
        ctypes.POINTER(_DataBlob),
    ]
    crypt32.CryptUnprotectData.restype = ctypes.c_int
    kernel32.LocalFree.argtypes = [ctypes.c_void_p]
    kernel32.LocalFree.restype = ctypes.c_void_p
    return crypt32, kernel32


def _blob(data):
    buffer = ctypes.create_string_buffer(data, len(data))
    return _DataBlob(len(data), ctypes.cast(buffer, ctypes.c_void_p)), buffer


def _protect(data):
    crypt32, kernel32 = _windows_api()
    entropy, keep_entropy = _blob(_ENTROPY)
    source, keep_source = _blob(data)
    output = _DataBlob()
    ok = crypt32.CryptProtectData(
        ctypes.byref(source),
        "Shoujie release token",
        ctypes.byref(entropy),
        None,
        None,
        _CRYPTPROTECT_UI_FORBIDDEN,
        ctypes.byref(output),
    )
    if not ok:
        raise TokenStoreError("CryptProtectData failed: " + str(ctypes.WinError(ctypes.get_last_error())))
    try:
        return ctypes.string_at(output.pbData, output.cbData)
    finally:
        kernel32.LocalFree(output.pbData)


def _unprotect(data):
    crypt32, kernel32 = _windows_api()
    entropy, keep_entropy = _blob(_ENTROPY)
    source, keep_source = _blob(data)
    output = _DataBlob()
    ok = crypt32.CryptUnprotectData(
        ctypes.byref(source),
        None,
        ctypes.byref(entropy),
        None,
        None,
        _CRYPTPROTECT_UI_FORBIDDEN,
        ctypes.byref(output),
    )
    if not ok:
        raise TokenStoreError("CryptUnprotectData failed: " + str(ctypes.WinError(ctypes.get_last_error())))
    try:
        return ctypes.string_at(output.pbData, output.cbData)
    finally:
        kernel32.LocalFree(output.pbData)


def save_token(token):
    """Encrypt and atomically replace the stored token; returns its path."""
    token = (token or "").strip()
    if not token:
        raise TokenStoreError("empty GitHub token")
    if "\n" in token or "\r" in token:
        raise TokenStoreError("GitHub token contains a line break")
    path = token_path()
    path.parent.mkdir(parents=True, exist_ok=True)
    encrypted = _protect(token.encode("utf-8"))
    temp = path.with_name(path.name + ".tmp")
    try:
        temp.write_bytes(_MAGIC + encrypted)
        os.replace(temp, path)
    finally:
        try:
            if temp.exists():
                temp.unlink()
        except OSError:
            pass
    return path


def load_token():
    """Return the stored token, or None when none has been saved yet."""
    path = token_path()
    if not path.is_file():
        return None
    try:
        raw = path.read_bytes()
        if not raw.startswith(_MAGIC):
            raise TokenStoreError("stored GitHub token has an unknown format")
        return _unprotect(raw[len(_MAGIC):]).decode("utf-8").strip()
    except TokenStoreError:
        raise
    except Exception as exc:
        raise TokenStoreError(
            "stored GitHub token cannot be read for this Windows user; re-run --store-token"
        ) from exc


def delete_token():
    """Remove the stored token. Returns True when a file was removed."""
    path = token_path()
    existed = path.is_file()
    try:
        path.unlink()
    except FileNotFoundError:
        existed = False
    return existed
