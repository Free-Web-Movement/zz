#!/usr/bin/env bash
set -euo pipefail

#===============================================================================
# ZZ 项目发布构建
#
# 发布物分两类：
#   1. 客户端 APK：必须包含全部 ABI 架构的原生库
#      （arm64-v8a / armeabi-v7a / x86 / x86_64），单一 universal APK。
#   2. 服务器端：仅 Linux（x86_64）。按不同 glibc 环境发布二进制：
#      - glibc 动态链接版（按构建机所需 GLIBC 版本命名，如 glibc2.39）
#      - musl 静态版（无 glibc 依赖，适用于 Debian 12 glibc 2.36 及更老环境）
#
# 用法：
#   scripts/build-release.sh [输出目录]
# 默认输出：release-dist/
#===============================================================================

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust/crypto_currency"
OUT_DIR="${1:-$ROOT_DIR/release-dist}"

VERSION_NAME=$(grep -m1 'versionName' "$ROOT_DIR/app/build.gradle.kts" | sed 's/.*"\(.*\)".*/\1/')
VERSION_NAME="${VERSION_NAME:-1.0}"

mkdir -p "$OUT_DIR"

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

echo "==> [2/2] 构建 Linux 服务器端二进制（多 glibc 兼容）"
"$RUST_DIR/scripts/build-server-linux.sh" "$OUT_DIR"

(
    cd "$OUT_DIR"
    rm -f SHA256SUMS
    sha256sum $(find . -maxdepth 1 -type f ! -name SHA256SUMS -printf '%f\n' | sort) > SHA256SUMS
)

echo
echo "==> 发布物已生成: $OUT_DIR"
ls -lh "$OUT_DIR"
