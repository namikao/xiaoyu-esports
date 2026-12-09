#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把一个或多个 .so 打进可安装的模块 APK（无 Root：安装后全部落在 nativeLibraryDir）。"""
from __future__ import annotations

import os
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path

MODULE_PACKAGE = "com.debuggc.module"
ASSETS_DIR = Path(__file__).resolve().parent / "module_apk_assets"
SHELL_APK = ASSETS_DIR / "module_unsigned_shell.apk"
KEYSTORE = ASSETS_DIR / "module.keystore"
KEY_ALIAS = "module"
KEY_PASS = "211module"


def _find_java() -> str | None:
    env = os.environ.get("JAVA_HOME")
    if env:
        for name in ("java", "java.exe"):
            p = Path(env) / "bin" / name
            if p.is_file():
                return str(p)
    return shutil.which("java")


def _find_apksigner_jar() -> Path | None:
    bundled = ASSETS_DIR / "apksigner.jar"
    if bundled.is_file():
        return bundled
    for c in (
        Path(r"D:\Android\Sdk\build-tools\36.1.0\lib\apksigner.jar"),
        Path("/opt/android-sdk/build-tools/36.1.0/lib/apksigner.jar"),
    ):
        if c.is_file():
            return c
    return None


def _find_jarsigner() -> str | None:
    return shutil.which("jarsigner")


def _normalize_so_name(name: str, fallback: str = "module.so") -> str:
    n = (name or fallback).strip() or fallback
    if not n.lower().endswith(".so"):
        n += ".so"
    return Path(n).name


def _sign_apk(unsigned: Path, signed_tmp: Path) -> None:
    java = _find_java()
    apksigner_jar = _find_apksigner_jar()
    if java and apksigner_jar:
        subprocess.run(
            [
                java,
                "-jar",
                str(apksigner_jar),
                "sign",
                "--ks",
                str(KEYSTORE),
                "--ks-pass",
                f"pass:{KEY_PASS}",
                "--key-pass",
                f"pass:{KEY_PASS}",
                "--ks-key-alias",
                KEY_ALIAS,
                "--out",
                str(signed_tmp),
                str(unsigned),
            ],
            check=True,
        )
        return
    jarsigner = _find_jarsigner()
    if not jarsigner:
        raise RuntimeError("服务器需要 Java（及 apksigner.jar 或 jarsigner）才能签名模块 APK")
    shutil.copy2(unsigned, signed_tmp)
    subprocess.run(
        [
            jarsigner,
            "-keystore",
            str(KEYSTORE),
            "-storepass",
            KEY_PASS,
            "-keypass",
            KEY_PASS,
            "-sigalg",
            "SHA256withRSA",
            "-digestalg",
            "SHA-256",
            str(signed_tmp),
            KEY_ALIAS,
        ],
        check=True,
    )


def build_module_apk_many(
    so_files: list[tuple[Path, str]],
    out_apk: Path,
) -> Path:
    """
    so_files: [(本地 so 路径, zip 内文件名), ...]
    多个 SO 打进同一个模块包，安装后 lib/arm64 里都能看到。
    """
    if not so_files:
        raise ValueError("至少需要一个 SO")
    if not SHELL_APK.is_file():
        raise FileNotFoundError(f"缺少壳 APK: {SHELL_APK}")
    if not KEYSTORE.is_file():
        raise FileNotFoundError(f"缺少签名证书: {KEYSTORE}")

    entries: list[tuple[Path, str]] = []
    seen: set[str] = set()
    for path, name in so_files:
        p = Path(path)
        if not p.is_file():
            raise FileNotFoundError(f"SO 不存在: {p}")
        n = _normalize_so_name(name, p.name)
        # 重名保留后者
        if n in seen:
            entries = [(ep, en) for ep, en in entries if en != n]
        seen.add(n)
        entries.append((p, n))

    out_apk = Path(out_apk)
    out_apk.parent.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="modapk_") as td:
        td_path = Path(td)
        unsigned = td_path / "unsigned.apk"
        with zipfile.ZipFile(SHELL_APK, "r") as zin, zipfile.ZipFile(
            unsigned, "w", compression=zipfile.ZIP_DEFLATED
        ) as zout:
            for info in zin.infolist():
                if info.filename.startswith("META-INF/"):
                    continue
                if info.filename.startswith("lib/arm64-v8a/") and info.filename.endswith(".so"):
                    continue
                zout.writestr(info, zin.read(info.filename))
            for so_path, name in entries:
                zi = zipfile.ZipInfo(f"lib/arm64-v8a/{name}")
                zi.compress_type = zipfile.ZIP_DEFLATED
                zi.external_attr = (0o755 & 0xFFFF) << 16
                zout.writestr(zi, so_path.read_bytes())

        signed_tmp = td_path / "signed.apk"
        _sign_apk(unsigned, signed_tmp)
        shutil.copy2(signed_tmp, out_apk)

    return out_apk


def build_module_apk(so_path: Path, out_apk: Path, so_entry_name: str | None = None) -> Path:
    name = _normalize_so_name(so_entry_name or Path(so_path).name)
    return build_module_apk_many([(Path(so_path), name)], out_apk)


if __name__ == "__main__":
    import sys

    if len(sys.argv) < 3:
        print("usage: module_apk.py <so> <out.apk> [entry_name.so]")
        raise SystemExit(2)
    entry = sys.argv[3] if len(sys.argv) > 3 else None
    p = build_module_apk(Path(sys.argv[1]), Path(sys.argv[2]), entry)
    print("ok", p, p.stat().st_size)
