#!/usr/bin/env python3
"""
Récupère les bibliothèques natives FreeRDP déjà compilées, sans rien compiler.

Elles sont extraites de l'appli officielle aFreeRDP publiée sur F-Droid
(compilée et signée par F-Droid à partir du code source de FreeRDP, licence Apache 2.0),
puis copiées dans app/src/main/jniLibs/<architecture>/.

Utilisation (Windows, macOS ou Linux, Python 3.8+) :
    python native/get-freerdp-libs.py                 # téléphones (arm64-v8a)
    python native/get-freerdp-libs.py --emulator      # + émulateur Android Studio (x86_64)
    python native/get-freerdp-libs.py --all           # arm64-v8a, armeabi-v7a, x86_64
"""
import argparse
import io
import pathlib
import shutil
import sys
import urllib.error
import urllib.request
import zipfile

# Version de FreeRDP attendue par le pont Java (LibFreeRDP.java).
FREERDP_VERSION = "3.34.1"
# Code de version F-Droid = 33401 + numéro d'architecture (convention du projet aFreeRDP).
APKS = {
    "arm64-v8a": "https://f-droid.org/repo/com.freerdp.afreerdp_3340103.apk",
    "armeabi-v7a": "https://f-droid.org/repo/com.freerdp.afreerdp_3340102.apk",
    "x86_64": "https://f-droid.org/repo/com.freerdp.afreerdp_3340109.apk",
}
# Bibliothèques propres à l'appli aFreeRDP, inutiles ici.
SKIP = {"libsqlcipher.so", "libpng.so", "libwebpdecoder.so", "libwebpdemux.so", "libwebpmux.so"}

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "app" / "src" / "main" / "jniLibs"


def download(url: str) -> bytes:
    print(f"  Téléchargement de {url}")
    req = urllib.request.Request(url, headers={"User-Agent": "rdpclient-setup"})
    with urllib.request.urlopen(req) as resp:
        total = int(resp.headers.get("Content-Length") or 0)
        buf = io.BytesIO()
        while True:
            chunk = resp.read(1 << 20)
            if not chunk:
                break
            buf.write(chunk)
            if total:
                print(f"\r  {buf.tell() * 100 // total:3d} %  ({buf.tell() >> 20} / {total >> 20} Mo)", end="", flush=True)
        print()
        return buf.getvalue()


def extract(abi: str) -> None:
    print(f"\n==> {abi} (FreeRDP {FREERDP_VERSION})")
    data = download(APKS[abi])
    dest = OUT / abi
    if dest.exists():
        shutil.rmtree(dest)
    dest.mkdir(parents=True)
    prefix = f"lib/{abi}/"
    count = 0
    with zipfile.ZipFile(io.BytesIO(data)) as apk:
        for name in apk.namelist():
            if not name.startswith(prefix) or not name.endswith(".so"):
                continue
            filename = name[len(prefix):]
            if "/" in filename or filename in SKIP:
                continue
            (dest / filename).write_bytes(apk.read(name))
            count += 1
    if not (dest / "libfreerdp-android.so").exists():
        sys.exit(f"Erreur : libfreerdp-android.so absent de l'APK {abi}.")
    print(f"  {count} bibliothèques copiées dans {dest.relative_to(ROOT)}")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--emulator", action="store_true", help="ajoute x86_64 (émulateur)")
    parser.add_argument("--all", action="store_true", help="toutes les architectures")
    args = parser.parse_args()

    abis = ["arm64-v8a"]
    if args.emulator:
        abis.append("x86_64")
    if args.all:
        abis = ["arm64-v8a", "armeabi-v7a", "x86_64"]

    for abi in abis:
        try:
            extract(abi)
        except urllib.error.HTTPError as e:
            sys.exit(
                f"\nErreur {e.code} : cette version n'est plus disponible sur F-Droid.\n"
                "Compile FreeRDP avec native/build-freerdp.sh (voir native/README.md)."
            )
    print("\nTerminé ! Synchronise le projet dans Android Studio puis lance l'appli.")


if __name__ == "__main__":
    main()
