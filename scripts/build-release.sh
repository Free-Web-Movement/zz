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
    echo "==> [1/2] 构建 Android 客户端 release APK（包含全部 ABI 架构）"
    (cd "$ROOT_DIR" && ./gradlew :app:assembleRelease)

    APK=$(find "$ROOT_DIR/app/build/outputs/apk/release" -maxdepth 1 -name '*.apk' | head -1)
    if [ -z "$APK" ]; then
        echo "未找到 release APK" >&2
        exit 1
    fi

    APK_ENTRIES=$(unzip -Z1 "$APK")
    for abi in arm64-v8a armeabi-v7a x86 x86_64; do
        for lib in libfwmc.so libzz_rs.so; do
            if ! grep -qx "lib/$abi/$lib" <<< "$APK_ENTRIES"; then
                echo "APK 缺少架构库: lib/$abi/$lib" >&2
                exit 1
            fi
        done
    done

    APK_OUT="$OUT_DIR/zz-${VERSION_NAME}-android-universal.apk"
    cp "$APK" "$APK_OUT"
    echo "    APK: $APK_OUT"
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
