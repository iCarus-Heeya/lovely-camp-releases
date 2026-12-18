#!/usr/bin/env python3
"""Protect the startup images and verify they are included in release APKs."""

import argparse
from collections import Counter
import hashlib
import io
import json
import os
from pathlib import Path, PurePosixPath
import re
import secrets
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_IMAGES = ROOT / "app/src/main/assets/splash"
DEFAULT_BUNDLE = ROOT / "app/splash-assets/images.enc"
DEFAULT_MANIFEST = ROOT / "app/splash-assets/manifest.json"
KEY_ENV = "CAMP_SPLASH_BUNDLE_KEY_V1"
CREDENTIAL_HOST = "splash-assets.lovely-camp.invalid"
CREDENTIAL_USER = "bundle-v1"
ITERATIONS = 310_000
EXTENSIONS = {".jpg", ".jpeg", ".png"}


def digest(data):
    return hashlib.sha256(data).hexdigest()


def credential_key():
    key = os.environ.get(KEY_ENV)
    if key:
        return key
    if os.name == "nt":
        env = os.environ.copy()
        env.update(GIT_TERMINAL_PROMPT="0", GCM_INTERACTIVE="Never")
        query = f"protocol=https\nhost={CREDENTIAL_HOST}\nusername={CREDENTIAL_USER}\n\n"
        try:
            result = subprocess.run(
                ["git", "credential", "fill"], input=query.encode(), capture_output=True,
                timeout=20, env=env, check=False
            )
            fields = dict(line.split(b"=", 1) for line in result.stdout.splitlines() if b"=" in line)
            if result.returncode == 0 and fields.get(b"username") == CREDENTIAL_USER.encode() and fields.get(b"password"):
                return fields[b"password"].decode("ascii")
        except (OSError, subprocess.SubprocessError, UnicodeError):
            pass
    raise ValueError(f"启动图密钥不可用，请配置 {KEY_ENV}。")


def crypt(data, decrypt=False):
    env = os.environ.copy()
    env[KEY_ENV] = credential_key()
    command = [
        "openssl", "enc", "-aes-256-cbc", "-pbkdf2", "-iter", str(ITERATIONS),
        "-md", "sha256", "-pass", f"env:{KEY_ENV}",
    ]
    if decrypt:
        command.append("-d")
    try:
        result = subprocess.run(command, input=data, capture_output=True, env=env, check=False)
    except OSError as exc:
        raise ValueError("无法启动 OpenSSL。") from exc
    if result.returncode:
        raise ValueError("启动图素材包加解密失败。")
    return result.stdout


def image_files(directory):
    directory = Path(directory)
    if not directory.is_dir():
        return []
    return sorted(
        (p for p in directory.iterdir()
         if p.is_file() and not p.is_symlink() and p.suffix.lower() in EXTENSIONS),
        key=lambda p: p.name.casefold(),
    )


def get_manifest(path):
    value = json.loads(Path(path).read_text(encoding="utf-8"))
    if value.get("schemaVersion") != 1 or value.get("iterations") != ITERATIONS:
        raise ValueError("启动图清单版本不受支持。")
    if value.get("cipher") != "aes-256-cbc-pbkdf2-sha256":
        raise ValueError("启动图素材包格式不受支持。")
    for field in ("encryptedSha256", "archiveSha256"):
        if not re.fullmatch(r"[0-9a-f]{64}", value.get(field, "")):
            raise ValueError("启动图清单摘要无效。")
    entries = value.get("images")
    if not isinstance(entries, list) or not entries:
        raise ValueError("启动图清单为空。")
    names = set()
    for entry in entries:
        if not isinstance(entry, dict):
            raise ValueError("启动图清单内容无效。")
        name, size, sha = entry.get("name"), entry.get("bytes"), entry.get("sha256")
        if not isinstance(name, str) or not re.fullmatch(r"splash-\d{4}\.(jpg|jpeg|png)", name):
            raise ValueError("启动图清单文件名无效。")
        if name in names or not isinstance(size, int) or isinstance(size, bool) or size <= 0:
            raise ValueError("启动图清单内容无效。")
        if not isinstance(sha, str) or not re.fullmatch(r"[0-9a-f]{64}", sha):
            raise ValueError("启动图清单摘要无效。")
        names.add(name)
    return value


def image_counter(paths):
    values = Counter()
    for path in paths:
        data = path.read_bytes()
        values[(len(data), digest(data))] += 1
    return values


def expected_counter(manifest):
    return Counter((item["bytes"], item["sha256"]) for item in manifest["images"])


def missing_images(manifest, found):
    return sum((expected_counter(manifest) - found).values())


def pack(images_dir, bundle_path, manifest_path):
    files = image_files(images_dir)
    if not files:
        raise ValueError("没有可打包的启动图片。")
    images = []
    for path in files:
        data = path.read_bytes()
        if not data:
            raise ValueError("启动图片为空。")
        images.append((digest(data), path.suffix.lower(), data))
    images.sort(key=lambda item: (item[0], item[1]))
    archive = io.BytesIO()
    entries = []
    with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_STORED) as output:
        for index, (sha, extension, data) in enumerate(images, start=1):
            name = f"splash-{index:04d}{extension}"
            info = zipfile.ZipInfo(name, (2020, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_STORED
            info.external_attr = 0o600 << 16
            output.writestr(info, data)
            entries.append({"name": name, "bytes": len(data), "sha256": sha})
    plain = archive.getvalue()
    encrypted = crypt(plain)
    if crypt(encrypted, decrypt=True) != plain:
        raise ValueError("启动图素材包往返校验失败。")
    manifest = {
        "schemaVersion": 1, "cipher": "aes-256-cbc-pbkdf2-sha256",
        "iterations": ITERATIONS, "encryptedSha256": digest(encrypted),
        "archiveSha256": digest(plain), "images": entries,
    }
    bundle_path, manifest_path = Path(bundle_path), Path(manifest_path)
    bundle_path.parent.mkdir(parents=True, exist_ok=True)
    manifest_path.parent.mkdir(parents=True, exist_ok=True)
    suffix = secrets.token_hex(6)
    temporary_bundle = bundle_path.with_name(bundle_path.name + "." + suffix + ".tmp")
    temporary_manifest = manifest_path.with_name(manifest_path.name + "." + suffix + ".tmp")
    temporary_bundle.write_bytes(encrypted)
    temporary_manifest.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    os.replace(temporary_bundle, bundle_path)
    os.replace(temporary_manifest, manifest_path)
    return len(entries)


def restore(directory, bundle_path, manifest_path):
    manifest = get_manifest(manifest_path)
    encrypted = Path(bundle_path).read_bytes()
    if digest(encrypted) != manifest["encryptedSha256"]:
        raise ValueError("启动图加密素材包摘要不匹配。")
    plain = crypt(encrypted, decrypt=True)
    if digest(plain) != manifest["archiveSha256"]:
        raise ValueError("启动图素材包摘要不匹配。")
    expected = {entry["name"]: entry for entry in manifest["images"]}
    contents = {}
    with zipfile.ZipFile(io.BytesIO(plain)) as archive:
        items = archive.infolist()
        if len(items) != len(expected) or {item.filename for item in items} != set(expected):
            raise ValueError("启动图素材包文件清单不匹配。")
        for item in items:
            if item.is_dir() or item.filename != PurePosixPath(item.filename).name:
                raise ValueError("启动图素材包含无效路径。")
            data = archive.read(item)
            record = expected[item.filename]
            if len(data) != record["bytes"] or digest(data) != record["sha256"]:
                raise ValueError("启动图素材内容不匹配。")
            contents[item.filename] = data
    directory = Path(directory)
    if directory.is_symlink():
        raise ValueError("启动图目录不应是符号链接。")
    directory.mkdir(parents=True, exist_ok=True)
    available = image_counter(image_files(directory))
    writes = []
    for record in manifest["images"]:
        key = (record["bytes"], record["sha256"])
        if available[key]:
            available[key] -= 1
            continue
        target = directory / record["name"]
        if target.exists() or target.is_symlink():
            raise ValueError("启动图目标文件已存在且内容不同。")
        writes.append((target, contents[record["name"]]))
    for target, data in writes:
        with target.open("xb") as output:
            output.write(data)
    if missing_images(manifest, image_counter(image_files(directory))):
        raise ValueError("启动图恢复不完整。")
    return len(expected)


def verify_apk(apk_path, manifest_path):
    manifest = get_manifest(manifest_path)
    found = Counter()
    with zipfile.ZipFile(apk_path) as archive:
        for item in archive.infolist():
            path = PurePosixPath(item.filename)
            if item.is_dir() or path.parent != PurePosixPath("assets/splash") or path.suffix.lower() not in EXTENSIONS:
                continue
            hasher = hashlib.sha256()
            with archive.open(item) as image:
                for chunk in iter(lambda: image.read(1024 * 1024), b""):
                    hasher.update(chunk)
            found[(item.file_size, hasher.hexdigest())] += 1
    missing = missing_images(manifest, found)
    if missing:
        raise ValueError(f"APK 缺少 {missing} 张已登记的启动图片。")
    return {
        "requiredImages": len(manifest["images"]),
        "verifiedImages": len(manifest["images"]),
        "additionalImages": sum(found.values()) - len(manifest["images"]),
        "encryptedBundleSha256": manifest["encryptedSha256"],
    }


def main():
    parser = argparse.ArgumentParser(description="打包、恢复和验证营地启动图")
    sub = parser.add_subparsers(dest="action", required=True)
    for action in ("pack", "restore"):
        command = sub.add_parser(action)
        command.add_argument("--images", type=Path, default=DEFAULT_IMAGES)
        command.add_argument("--bundle", type=Path, default=DEFAULT_BUNDLE)
        command.add_argument("--manifest", type=Path, default=DEFAULT_MANIFEST)
    command = sub.add_parser("verify-apk")
    command.add_argument("--apk", type=Path, required=True)
    command.add_argument("--manifest", type=Path, default=DEFAULT_MANIFEST)
    command.add_argument("--report", type=Path)
    args = parser.parse_args()
    try:
        if args.action == "pack":
            print(f"启动图素材包已生成，包含 {pack(args.images, args.bundle, args.manifest)} 张图片。")
        elif args.action == "restore":
            print(f"启动图已恢复并校验，共 {restore(args.images, args.bundle, args.manifest)} 张。")
        else:
            report = verify_apk(args.apk, args.manifest)
            if args.report:
                args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            print(f"APK 启动图校验通过，共 {report['verifiedImages']} 张。")
    except (ValueError, OSError, KeyError, TypeError, zipfile.BadZipFile, json.JSONDecodeError) as exc:
        print(f"启动图处理失败：{exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
