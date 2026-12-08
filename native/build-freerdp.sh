#!/usr/bin/env bash
# Compile les bibliothèques natives FreeRDP pour Android et les copie dans app/src/main/jniLibs/.
#
# À lancer sous Linux, macOS ou WSL (Windows) :   bash native/build-freerdp.sh
#
# Variables facultatives :
#   ABIS="arm64-v8a x86_64"   architectures à compiler (arm64-v8a = quasi tous les téléphones,
#                             x86_64 = émulateur Android Studio, armeabi-v7a = vieux téléphones 32 bits)
#   FREERDP_VERSION=3.34.2    version de FreeRDP
#   ANDROID_NDK_HOME=...      NDK déjà installé (sinon il est téléchargé automatiquement)
#   NDK_RELEASE=r29           version du NDK à télécharger
#   API_LEVEL=29              niveau d'API minimum (doit correspondre au minSdk de l'appli)
set -euo pipefail

FREERDP_VERSION="${FREERDP_VERSION:-3.34.2}"
NDK_RELEASE="${NDK_RELEASE:-r29}"
ABIS="${ABIS:-arm64-v8a x86_64}"
API_LEVEL="${API_LEVEL:-29}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(dirname "$SCRIPT_DIR")"
WORK_DIR="${WORK_DIR:-$HOME/.cache/rdpclient-freerdp}"
OUT_DIR="$PROJECT_DIR/app/src/main/jniLibs"

log() { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }
die() { printf '\n\033[1;31mErreur : %s\033[0m\n' "$*" >&2; exit 1; }

# ---------------------------------------------------------------- outils
missing=()
for tool in cmake ninja perl make pkg-config git curl unzip python3; do
  command -v "$tool" >/dev/null 2>&1 || missing+=("$tool")
done
if [ ${#missing[@]} -gt 0 ]; then
  die "outils manquants : ${missing[*]}
Sous Ubuntu / WSL :  sudo apt update && sudo apt install -y build-essential cmake ninja-build pkg-config perl git curl unzip python3"
fi

case "$(uname -s)" in
  Linux) HOST_TAG="linux-x86_64" ;;
  Darwin) HOST_TAG="darwin-x86_64" ;;
  *) die "système non pris en charge : $(uname -s). Sous Windows, utilise WSL (Ubuntu)." ;;
esac

mkdir -p "$WORK_DIR"

# ---------------------------------------------------------------- NDK
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-${ANDROID_NDK_LATEST_HOME:-}}}"
if [ -z "$NDK" ] || [ ! -f "$NDK/build/cmake/android.toolchain.cmake" ]; then
  NDK="$WORK_DIR/android-ndk-$NDK_RELEASE"
  if [ ! -f "$NDK/build/cmake/android.toolchain.cmake" ]; then
    os="linux"; [ "$HOST_TAG" = "darwin-x86_64" ] && os="darwin"
    url="https://dl.google.com/android/repository/android-ndk-$NDK_RELEASE-$os.zip"
    log "Téléchargement du NDK $NDK_RELEASE ($url)"
    curl -fL --retry 3 -o "$WORK_DIR/ndk.zip" "$url"
    unzip -q -o "$WORK_DIR/ndk.zip" -d "$WORK_DIR"
    rm -f "$WORK_DIR/ndk.zip"
  fi
fi
[ -f "$NDK/build/cmake/android.toolchain.cmake" ] || die "NDK introuvable dans $NDK"
log "NDK : $NDK"

# ---------------------------------------------------------------- sources FreeRDP
SRC="$WORK_DIR/FreeRDP-$FREERDP_VERSION"
if [ ! -d "$SRC/.git" ] && [ ! -f "$SRC/CMakeLists.txt" ]; then
  log "Téléchargement de FreeRDP $FREERDP_VERSION"
  git clone --depth 1 --branch "$FREERDP_VERSION" https://github.com/FreeRDP/FreeRDP.git "$SRC"
fi
CPP_DIR="$SRC/client/Android/Studio/freeRDPCore/src/main/cpp"
DEPS_ROOT="$SRC/client/Android/Studio/freeRDPCore/src/main/jniLibs"
[ -f "$CPP_DIR/CMakeLists.txt" ] || die "sources FreeRDP incomplètes dans $SRC"

TOOLCHAIN_BIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
SYSROOT_LIB="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/sysroot/usr/lib"
JOBS="$( (command -v nproc >/dev/null && nproc) || sysctl -n hw.ncpu 2>/dev/null || echo 4)"

# ---------------------------------------------------------------- compilation
for ABI in $ABIS; do
  case "$ABI" in
    arm64-v8a) TRIPLE="aarch64-linux-android" ;;
    armeabi-v7a) TRIPLE="arm-linux-androideabi" ;;
    x86_64) TRIPLE="x86_64-linux-android" ;;
    x86) TRIPLE="i686-linux-android" ;;
    *) die "architecture inconnue : $ABI" ;;
  esac

  BUILD="$WORK_DIR/build-$FREERDP_VERSION-$ABI"
  log "Compilation de FreeRDP pour $ABI (cela peut prendre 10 à 30 minutes la première fois)"
  cmake -G Ninja -S "$CPP_DIR" -B "$BUILD" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DCMAKE_SYSTEM_NAME=Android \
    -DCMAKE_SYSTEM_VERSION="$API_LEVEL" \
    -DCMAKE_ANDROID_ARCH_ABI="$ABI" \
    -DCMAKE_ANDROID_NDK="$NDK" \
    -DANDROID_NDK="$NDK" \
    -DANDROID_ABI="$ABI" \
    -DANDROID_PLATFORM="android-$API_LEVEL" \
    -DANDROID_STL=c++_shared \
    -DCMAKE_BUILD_TYPE=Release \
    -DWITH_OPENSSL=ON \
    -DWITH_CJSON=ON \
    -DWITH_FFMPEG=OFF \
    -DWITH_OPENH264=OFF \
    -DWITH_OPUS=OFF \
    -DWITH_PNG=OFF \
    -DWITH_WEBP=OFF \
    -DWITH_JPEG=OFF
  cmake --build "$BUILD" -j"$JOBS"

  DEST="$OUT_DIR/$ABI"
  mkdir -p "$DEST"
  find "$DEST" -maxdepth 1 -name '*.so' -exec rm -f {} +

  # Dépendances (OpenSSL, cJSON, uriparser, FreeRDP...) installées par CMake
  find -L "$DEPS_ROOT/$ABI" -maxdepth 1 -type f -name 'lib*.so' -exec cp -L {} "$DEST/" \;
  # Bibliothèque JNI elle-même
  JNI_LIB="$(find "$BUILD" -name 'libfreerdp-android.so' -print -quit)"
  [ -n "$JNI_LIB" ] || die "libfreerdp-android.so introuvable dans $BUILD"
  cp -L "$JNI_LIB" "$DEST/"
  # Bibliothèque C++ du NDK
  cp -L "$SYSROOT_LIB/$TRIPLE/libc++_shared.so" "$DEST/"
  # Allège les fichiers (retire les symboles de débogage)
  "$TOOLCHAIN_BIN/llvm-strip" --strip-unneeded "$DEST"/*.so

  # Vérifie que chaque dépendance est bien présente
  for lib in "$DEST"/*.so; do
    for needed in $("$TOOLCHAIN_BIN/llvm-readelf" -d "$lib" | sed -n 's/.*(NEEDED).*\[\(.*\)\]/\1/p'); do
      case "$needed" in
        libc.so|libm.so|libdl.so|liblog.so|libandroid.so|libjnigraphics.so|libz.so|libOpenSLES.so|libaaudio.so|libmediandk.so|libcamera2ndk.so|libEGL.so|libGLESv2.so|libvulkan.so) ;;
        *) [ -f "$DEST/$needed" ] || echo "  ATTENTION : $(basename "$lib") a besoin de $needed, absent de $DEST" ;;
      esac
    done
  done

  log "OK : $(ls "$DEST" | wc -l) bibliothèques copiées dans app/src/main/jniLibs/$ABI"
  ls -la "$DEST"
done

log "Terminé ! Ouvre (ou resynchronise) le projet dans Android Studio et lance l'appli."
