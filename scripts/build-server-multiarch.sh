#!/usr/bin/env bash
set -euo pipefail

#===============================================================================
# Linux 服务器端多架构【可执行二进制】发布构建（供 build-release.sh 与 APK 一起发布）
#
# 注意区分：
#   - 本脚本产出的是【可执行文件】（--bin fwmc，含 main，Entry point 非 0，可独立运行）；
#   - Android 的 JNI 动态库 libfwmc.so（--lib，cdylib）属于 APK 内部库，不在此产出。
#
# 产物写入 OUT_DIR：
#   - x86_64：glibc 动态版 + musl 静态版（复用 rust/crypto_currency/scripts/build-server-linux.sh）
#   - 其余架构：glibc 动态版，命名 fwmc-<version>-linux-<arch>-glibc<min_glibc>
# 默认架构：x86_64 aarch64 armv7 i686 riscv64
# 可通过环境变量 SERVER_ARCHES 覆盖（空格分隔，如 "x86_64 aarch64"）。
#===============================================================================

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust/crypto_currency"
OUT_DIR="${1:-$ROOT_DIR/release-dist}"
SERVER_ARCHES="${SERVER_ARCHES:-x86_64 aarch64 armv7 i686 riscv64}"

VERSION="$(cat "$RUST_DIR/packaging/VERSION" 2>/dev/null || grep '^version =' "$RUST_DIR/Cargo.toml" | head -1 | sed 's/.*"\(.*\)".*/\1/')"
mkdir -p "$OUT_DIR"

# 计算 ELF 所需最高 GLIBC 版本
min_glibc_ver() {
    local bin="$1"
    (objdump -T "$bin" 2>/dev/null || readelf -V "$bin" 2>/dev/null) \
        | grep -o 'GLIBC_[0-9.]*' | sed 's/^GLIBC_//' | sort -Vu | tail -1 || true
}

# 交叉编译参数（linker + C 编译器/归档器，供 ring / bundled sqlite 等 C 依赖使用）
triple_of() {
    case "$1" in
        aarch64) echo "aarch64-unknown-linux-gnu" ;;
        armv7)   echo "armv7-unknown-linux-gnueabihf" ;;
        i686)    echo "i686-unknown-linux-gnu" ;;
        riscv64) echo "riscv64gc-unknown-linux-gnu" ;;
        *)       echo "" ;;
    esac
}

gcc_prefix_of() {
    case "$1" in
        aarch64) echo "aarch64-linux-gnu-" ;;
        armv7)   echo "arm-linux-gnueabihf-" ;;
        i686)    echo "i686-linux-gnu-" ;;
        riscv64) echo "riscv64-linux-gnu-" ;;
        *)       echo "" ;;
    esac
}

for arch in $SERVER_ARCHES; do
    if [ "$arch" = "x86_64" ]; then
        echo "==> 构建 x86_64（glibc + musl-static）"
        "$RUST_DIR/scripts/build-server-linux.sh" "$OUT_DIR"
        continue
    fi

    triple="$(triple_of "$arch")"
    prefix="$(gcc_prefix_of "$arch")"
    if [ -z "$triple" ]; then
        echo "不支持的架构: $arch（可选 x86_64 / aarch64 / armv7 / i686 / riscv64）" >&2
        exit 1
    fi
    gcc="${prefix}gcc"
    ar="${prefix}ar"
    if ! command -v "$gcc" >/dev/null 2>&1; then
        echo "缺少交叉编译器 $gcc（安装对应 gcc-<arch>-linux-gnu 包）" >&2
        exit 1
    fi
    if ! rustup target list --installed 2>/dev/null | grep -qx "$triple"; then
        rustup target add "$triple"
    fi

    echo "==> 构建 $arch（$triple，使用 $gcc）"
    triple_upper="$(echo "$triple" | tr 'a-z-' 'A-Z_')"
    (
        triple_us="$(echo "$triple" | tr '-' '_')"
        export "CARGO_TARGET_${triple_upper}_LINKER=$gcc"
        export "CC_${triple}=$gcc"
        export "CC_${triple_us}=$gcc"
        export "CC_${triple_upper}=$gcc"
        if command -v "$ar" >/dev/null 2>&1; then
            export "AR_${triple}=$ar"
            export "AR_${triple_us}=$ar"
            export "AR_${triple_upper}=$ar"
        fi
        cd "$RUST_DIR"
        cargo build --profile server --bin fwmc --no-default-features --target "$triple"
    )

    bin="$RUST_DIR/target/$triple/server/fwmc"
    [ -f "$bin" ] || { echo "未找到构建产物 $bin" >&2; exit 1; }
    gv="$(min_glibc_ver "$bin")"
    [ -n "$gv" ] || gv="unknown"
    out="$OUT_DIR/fwmc-${VERSION}-linux-${arch}-glibc${gv}"
    cp "$bin" "$out"
    chmod 755 "$out"
    echo "    $out（需要 GLIBC >= $gv）"
done

# 校验 OUT_DIR 中的发布物都是可执行二进制（有非 0 入口点），防止误放 JNI 共享库
for f in "$OUT_DIR"/fwmc-*; do
    [ -f "$f" ] || continue
    [ -x "$f" ] || { echo "不是可执行权限: $f" >&2; exit 1; }
    ep=$(readelf -h "$f" | awk '/Entry point address/ {print $NF}')
    if [ -z "$ep" ] || [ "$ep" = "0x0" ] || [ "$ep" = "0" ]; then
        echo "产物无有效可执行入口（可能是 .so 共享库而非可执行文件）: $f (entry=$ep)" >&2
        exit 1
    fi
done

echo "==> 服务器端可执行二进制汇总"
ls -lh "$OUT_DIR"
