#!/usr/bin/env python3
"""Windows DPAPI-backed storage for the local APK signing key password.

The password is encrypted for the current Windows user and kept under
%LOCALAPPDATA%\\ShoujieRelease, never in the repository. Set
SHOUJIE_SIGNING_STORE only in tests to redirect the encrypted file. CI and
other non-Windows environments should provide SHOUJIE_KEY_PASS directly.
"""

import argparse
import ctypes
import getpass
import os
import sys
from pathlib import Path


_CRYPTPROTECT_UI_FORBIDDEN = 0x01
_ENTROPY = b"shoujie-release-signing-key-v1"
_MAGIC = b"SJDPAPI1\n"


class SigningStoreError(RuntimeError):
    pass


class _DataBlob(ctypes.Structure):
    _fields_ = [("cbData", ctypes.c_uint32), ("pbData", ctypes.c_void_p)]


def signing_path():
    override = os.environ.get("SHOUJIE_SIGNING_STORE", "").strip()
    if override:
        return Path(override)
    base = os.environ.get("LOCALAPPDATA")
    root = Path(base) if base else Path.home() / "AppData" / "Local"
    return root / "ShoujieRelease" / "signing.dpapi"


def _windows_api():
    if os.name != "nt":
        raise SigningStoreError("DPAPI signing storage is only available on Windows")
    try:
        crypt32 = ctypes.WinDLL("crypt32", use_last_error=True)
        kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
    except (AttributeError, OSError) as exc:
        raise SigningStoreError("Windows DPAPI is unavailable: " + str(exc))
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
        "Shoujie signing key password",
        ctypes.byref(entropy),
        None,
        None,
        _CRYPTPROTECT_UI_FORBIDDEN,
        ctypes.byref(output),
    )
    if not ok:
        raise SigningStoreError(
            "CryptProtectData failed: " + str(ctypes.WinError(ctypes.get_last_error()))
        )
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
        raise SigningStoreError(
            "CryptUnprotectData failed: " + str(ctypes.WinError(ctypes.get_last_error()))
        )
    try:
        return ctypes.string_at(output.pbData, output.cbData)
    finally:
        kernel32.LocalFree(output.pbData)


def save_password(password):
    """Encrypt and atomically replace the signing password; returns its path."""
    password = password or ""
    if not password.strip():
        raise SigningStoreError("empty signing password")
    if "\n" in password or "\r" in password:
        raise SigningStoreError("signing password contains a line break")
    path = signing_path()
    path.parent.mkdir(parents=True, exist_ok=True)
    encrypted = _protect(password.encode("utf-8"))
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


def load_password():
    """Return the stored signing password, or None when none has been saved."""
    path = signing_path()
    if not path.is_file():
        return None
    try:
        raw = path.read_bytes()
        if not raw.startswith(_MAGIC):
            raise SigningStoreError("stored signing password has an unknown format")
        password = _unprotect(raw[len(_MAGIC):]).decode("utf-8")
        if not password.strip():
            raise SigningStoreError("stored signing password is empty")
        return password
    except SigningStoreError:
        raise
    except Exception as exc:
        raise SigningStoreError(
            "stored signing password cannot be read for this Windows user; run --store-password"
        ) from exc


def delete_password():
    """Remove the stored signing password. Returns True when a file was removed."""
    path = signing_path()
    existed = path.is_file()
    try:
        path.unlink()
    except FileNotFoundError:
        existed = False
    return existed


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="Store or inspect the local Shoujie APK signing password."
    )
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--store-password", action="store_true")
    group.add_argument("--forget-password", action="store_true")
    group.add_argument("--status", action="store_true")
    group.add_argument(
        "--print-password",
        action="store_true",
        help="internal use by build.sh; prints the password to stdout for capture",
    )
    args = parser.parse_args(argv)
    try:
        if args.store_password:
            password = getpass.getpass("Signing key password (input hidden): ")
            if not password.strip():
                raise SigningStoreError("empty signing password")
            again = getpass.getpass("Repeat signing key password: ")
            if password != again:
                raise SigningStoreError("signing passwords do not match")
            path = save_password(password)
            print("Stored signing password securely for this Windows user: " + str(path))
            return 0
        if args.forget_password:
            removed = delete_password()
            print("Stored signing password removed." if removed else "No stored signing password.")
            return 0
        if args.status:
            password = load_password()
            print(
                "Stored signing password: " + ("available" if password is not None else "not configured")
            )
            print("Store path: " + str(signing_path()))
            return 0
        password = load_password()
        if password is None:
            raise SigningStoreError(
                "no stored signing password; run tools/signing_store.py --store-password "
                "or set SHOUJIE_KEY_PASS"
            )
        sys.stdout.write(password + "\n")
        return 0
    except SigningStoreError as exc:
        print("ERROR: " + str(exc), file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
