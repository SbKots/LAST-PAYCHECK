"""Проверка APK перед публикацией. Содержимое найденных секретов не выводится."""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import sys
import zipfile


def run(tool, *args, check=True):
    result = subprocess.run([str(tool), *args], capture_output=True, text=True, errors="replace")
    if check and result.returncode:
        raise SystemExit(f"Не выполнена проверка {Path(tool).name}; публикация запрещена")
    return result


def check_datastore_fields(apk, mapping):
    expected = {
        "androidx.datastore.preferences.PreferencesProto$Value": {"valueCase_", "value_"},
        "androidx.datastore.preferences.PreferencesProto$PreferenceMap": {"preferences_"},
        "androidx.datastore.preferences.PreferencesProto$StringSet": {"strings_"},
    }
    descriptors = {}
    for line in mapping.read_text(encoding="utf-8").splitlines():
        header = re.match(r"^(\S+) -> \S+:$", line)
        if header and header[1] in expected:
            name = line.split(" -> ")[1][:-1].replace(".", "/")
            descriptors[f"L{name};"] = expected[header[1]]
    if len(descriptors) != len(expected):
        raise SystemExit("В mapping.txt отсутствуют классы DataStore protobuf")
    found = {name: set() for name in descriptors}
    with zipfile.ZipFile(apk) as archive:
        for item in archive.infolist():
            if not item.filename.endswith(".dex"):
                continue
            data = archive.read(item)
            if not data.startswith(b"dex\n"):
                raise SystemExit("Неизвестный формат DEX")
            strings_offset = struct.unpack_from("<I", data, 60)[0]
            types_offset = struct.unpack_from("<I", data, 68)[0]
            fields_count, fields_offset = struct.unpack_from("<II", data, 80)
            strings = {}

            def string(index):
                if index not in strings:
                    offset = struct.unpack_from("<I", data, strings_offset + 4 * index)[0]
                    while data[offset] & 0x80:
                        offset += 1
                    offset += 1
                    strings[index] = data[offset:data.index(b"\0", offset)].decode("utf-8", errors="replace")
                return strings[index]

            for index in range(fields_count):
                owner, _, name = struct.unpack_from("<HHI", data, fields_offset + 8 * index)
                descriptor = string(struct.unpack_from("<I", data, types_offset + 4 * owner)[0])
                if descriptor in found:
                    found[descriptor].add(string(name))
    if any(not names.issubset(found[owner]) for owner, names in descriptors.items()):
        raise SystemExit("R8 удалил или переименовал поля DataStore protobuf; публикация запрещена")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT"))
    parser.add_argument("--expect-cert-sha256", default=os.environ.get("RELEASE_CERT_SHA256"))
    parser.add_argument("--allow-unsigned", action="store_true", help="Только аудит, не подготовка к публикации")
    parser.add_argument("--mapping", type=Path, default=Path(__file__).resolve().parents[1] / "app/build/outputs/mapping/release/mapping.txt")
    args = parser.parse_args()
    if args.sdk is None or not args.apk.is_file():
        parser.error("Нужны существующий APK и Android SDK")
    tools = args.sdk / "build-tools" / "35.0.0"
    aapt = tools / ("aapt.exe" if os.name == "nt" else "aapt")
    signer = tools / ("apksigner.bat" if os.name == "nt" else "apksigner")
    badging = run(aapt, "dump", "badging", str(args.apk)).stdout
    package = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'", badging, re.M)
    if package is None or package.groups() != ("com.lastpaycheck", "16", "1.0.0"):
        raise SystemExit("Неверные applicationId, versionCode или versionName")
    if "application-debuggable" in badging or "sdkVersion:'26'" not in badging or "targetSdkVersion:'35'" not in badging:
        raise SystemExit("Неверные SDK или включена отладка")
    manifest = run(aapt, "dump", "xmltree", str(args.apk), "AndroidManifest.xml").stdout
    for attribute in ("debuggable", "testOnly", "usesCleartextTraffic"):
        if re.search(rf"android:{attribute}\([^\n]*\(type 0x12\)0xffffffff", manifest):
            raise SystemExit(f"Недопустимый атрибут Manifest: {attribute}")
    if not re.search(r"android:usesCleartextTraffic\([^\n]*\(type 0x12\)0x0", manifest):
        raise SystemExit("Не подтверждён запрет открытого HTTP")
    forbidden = (
        rb"sb_secret_[A-Za-z0-9_-]{12,}", rb"sbp_[A-Za-z0-9]{20,}",
        rb"gh[pousr]_[A-Za-z0-9]{24,}", rb"github_pat_[A-Za-z0-9_]{25,}",
        rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----",
    )
    public_key_found = False
    with zipfile.ZipFile(args.apk) as archive:
        for item in archive.infolist():
            if not (item.filename.endswith(".dex") or item.filename.startswith("assets/")):
                continue
            data = archive.read(item)
            if any(re.search(pattern, data) for pattern in forbidden):
                raise SystemExit("Обнаружен потенциальный приватный секрет; публикация запрещена")
            public_key_found |= re.search(rb"sb_publishable_[A-Za-z0-9_-]+", data) is not None
            for token in re.findall(rb"eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+", data):
                try:
                    payload = token.split(b".")[1]
                    claims = json.loads(base64.urlsafe_b64decode(payload + b"=" * (-len(payload) % 4)))
                except (ValueError, UnicodeDecodeError):
                    continue
                if isinstance(claims, dict) and claims.get("role") == "service_role":
                    raise SystemExit("Обнаружен service_role JWT; публикация запрещена")
    if not public_key_found:
        raise SystemExit("В APK отсутствует публичный ключ Supabase")
    if not args.mapping.is_file():
        raise SystemExit("Нужен mapping.txt из той же R8-сборки")
    check_datastore_fields(args.apk, args.mapping)
    signature = run(signer, "verify", "--verbose", "--print-certs", str(args.apk), check=False)
    signed = signature.returncode == 0
    fingerprint = None
    if signed:
        if re.search(r"Signer #\d+ certificate DN:.*Android Debug", signature.stdout, re.I):
            raise SystemExit("Debug-сертификат запрещён для финального релиза")
        fingerprints = re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)", signature.stdout)
        if len(fingerprints) != 1:
            raise SystemExit("Ожидался один сертификат подписи")
        fingerprint = fingerprints[0].lower()
        if args.expect_cert_sha256:
            expected = args.expect_cert_sha256.replace(":", "").lower()
            if fingerprint != expected:
                raise SystemExit("Сертификат APK не совпадает с ожидаемым")
    elif not args.allow_unsigned:
        raise SystemExit("APK не подписан или подпись неверна; публикация запрещена")
    print(json.dumps({
        "applicationId": package[1], "versionCode": int(package[2]), "versionName": package[3],
        "signed": signed, "certificateSha256": fingerprint,
        "apkSha256": hashlib.sha256(args.apk.read_bytes()).hexdigest(),
        "secretScan": "PASS (heuristic)", "status": "SIGNED" if signed else "UNSIGNED - DO NOT DISTRIBUTE",
        "dataStoreFields": "PRESERVED",
    }, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    main()
