#!/usr/bin/env bash
set -euo pipefail

#===============================================================================
# ZZ 项目发布构建
#
# 发布物分两类：
#   1. 客户端 APK：必须包含全部 ABI 架构的原生库
#      （arm64-v8a / armeabi-v7a / x86 / x86_64），单一 universal APK。
#   2. 服务器端：仅 Linux，多架构（默认 x86_64 / aarch64 / armv7 / i686 / riscv64）。
#      - x86_64 含 glibc 动态版与 musl 静态版（musl 版兼容旧 glibc 系统）
#      - 其余架构为 glibc 动态版（按二进制所需 GLIBC 版本命名）
#
# 用法：
#   scripts/build-release.sh [输出目录]
# 默认输出：release-dist/
# 环境变量：
#   SERVER_ARCHES：服务器二进制架构（默认 "x86_64 aarch64 armv7 i686 riscv64"）
#   SKIP_APK=1：跳过 APK 构建（仅生成服务器二进制，供无 Android SDK 环境使用）
#===============================================================================

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
OUT_DIR="${1:-$ROOT_DIR/release-dist}"

VERSION_NAME=$(grep -m1 'versionName' "$ROOT_DIR/app/build.gradle.kts" | sed 's/.*"\(.*\)".*/\1/')
VERSION_NAME="${VERSION_NAME:-1.0}"

mkdir -p "$OUT_DIR"

if [ "${SKIP_APK:-0}" != "1" ]; then
    echo "==> [1/2] 构建 Android 客户端 release APK（4 个 ABI 单架构 + 1 个 universal）"
    (cd "$ROOT_DIR" && ./gradlew :app:assembleRelease)

    OUT_REL="$ROOT_DIR/app/build/outputs/apk/release"
    BT=$(ls -d /disk2vm/Android/Sdk/build-tools/* 2>/dev/null | sort -V | tail -1)
    [ -z "$BT" ] && BT=$(ls -d /run/media/eric/*/Android/Sdk/build-tools/* 2>/dev/null | sort -V | tail -1)
    [ -z "$BT" ] && BT=$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1)
    [ -d "$BT" ] || { echo "未找到 Android build-tools" >&2; exit 1; }
    KEYSTORE="${ALPHA_KEYSTORE:-$HOME/.android/debug.keystore}"
    KEYSTORE_PASS="${ALPHA_KEYSTORE_PASS:-android}"
    KEY_ALIAS="${ALPHA_KEY_ALIAS:-androiddebugkey}"
    KEY_PASS="${ALPHA_KEY_PASS:-$KEYSTORE_PASS}"

    sign_apk() {
        local src="$1" dst="$2"
        "$BT/zipalign" -f -p 4 "$src" /tmp/zz-release-aligned.apk
        "$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KEYSTORE_PASS" \
            --key-pass "pass:$KEY_PASS" --ks-key-alias "$KEY_ALIAS" \
            --out "$dst" /tmp/zz-release-aligned.apk
    }

    # universal
    UNI_SRC="$OUT_REL/app-universal-release-unsigned.apk"
    [ -f "$UNI_SRC" ] || UNI_SRC=$(find "$OUT_REL" -maxdepth 1 -name 'app-release-unsigned.apk' | head -1)
    [ -f "$UNI_SRC" ] || { echo "未找到 universal release APK" >&2; exit 1; }
    APK_ENTRIES=$(unzip -Z1 "$UNI_SRC")
    for abi in arm64-v8a armeabi-v7a x86 x86_64; do
        for lib in libfwmc.so libzz_rs.so; do
            if ! grep -qx "lib/$abi/$lib" <<< "$APK_ENTRIES"; then
                echo "universal APK 缺少架构库: lib/$abi/$lib" >&2
                exit 1
            fi
        done
    done
    sign_apk "$UNI_SRC" "$OUT_DIR/zz-${VERSION_NAME}-android-universal.apk"
    echo "    APK: $OUT_DIR/zz-${VERSION_NAME}-android-universal.apk"

    # 4 个单架构 APK
    for abi in arm64-v8a armeabi-v7a x86 x86_64; do
        SRC="$OUT_REL/app-${abi}-release-unsigned.apk"
        [ -f "$SRC" ] || { echo "未找到 $abi release APK" >&2; exit 1; }
        ENTRIES=$(unzip -Z1 "$SRC")
        for lib in libfwmc.so libzz_rs.so; do
            if ! grep -qx "lib/$abi/$lib" <<< "$ENTRIES"; then
                echo "$abi APK 缺少架构库: lib/$abi/$lib" >&2
                exit 1
            fi
        done
        sign_apk "$SRC" "$OUT_DIR/zz-${VERSION_NAME}-android-${abi}.apk"
        echo "    APK: $OUT_DIR/zz-${VERSION_NAME}-android-${abi}.apk"
    done
else
    echo "==> [1/2] SKIP_APK=1：跳过 APK 构建"
fi

echo "==> [2/2] 构建 Linux 服务器端多架构二进制"
"$ROOT_DIR/scripts/build-server-multiarch.sh" "$OUT_DIR"

(
    cd "$OUT_DIR"
    rm -f SHA256SUMS
    sha256sum $(find . -maxdepth 1 -type f ! -name SHA256SUMS -printf '%f\n' | sort) > SHA256SUMS
)

echo
echo "==> 发布物已生成: $OUT_DIR"
ls -lh "$OUT_DIR"
