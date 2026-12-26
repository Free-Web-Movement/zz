# 发布构建说明

## 发布物

运行 `./scripts/build-release.sh`，输出到 `release-dist/`：

| 发布物 | 说明 |
|---|---|
| `zz-<版本>-android-universal.apk` | Android 客户端，单一 APK 包含全部 4 种 ABI：`arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64`；构建脚本会校验 `libfwmc.so` 与 `libzz_rs.so` 均在包内 |
| `fwmc-<版本>-linux-x86_64-glibc<ver>` | Linux x86_64 glibc 动态链接版；`<ver>` 为二进制实际要求的最高 GLIBC 版本 |
| `fwmc-<版本>-linux-x86_64-musl-static` | Linux x86_64 musl 静态版；无 glibc 依赖，可在任意 glibc 版本环境运行（含 Debian 12 glibc 2.36 及更老系统） |
| `fwmc-<版本>-linux-aarch64-glibc<ver>` | Linux ARM64（aarch64，如 ARM 服务器 / 树莓派 64 位）glibc 版 |
| `fwmc-<版本>-linux-armv7-glibc<ver>` | Linux ARM32（armv7，如树莓派 32 位）glibc 版 |
| `fwmc-<版本>-linux-i686-glibc<ver>` | Linux x86 32 位（i686）glibc 版 |
| `fwmc-<版本>-linux-riscv64-glibc<ver>` | Linux RISC-V 64 位（riscv64）glibc 版 |
| `SHA256SUMS` | 全部发布物校验和 |

## JNI 动态库（`libfwmc.so`）与服务器可执行文件（`fwmc`）的区别

两者都由同一个 Rust 仓库编译，但用途、形态和发布位置完全不同，不能混用：

| 项 | Android JNI 动态库 `libfwmc.so` | Linux 服务器/节点可执行文件 `fwmc` |
|---|---|---|
| Cargo 构建目标 | `--lib`（`cdylib`） | `--bin fwmc`（可执行程序，含 `main`） |
| 构建命令 | `cargo ndk -t arm64-v8a -t armeabi-v7a -t x86 -t x86_64 -o fwmc/src/main/jniLibs build --release --lib` | `cargo build --profile server --bin fwmc --no-default-features [--target <triple>]` |
| ELF 类型与入口 | 共享库（`DYN`），`Entry point address` 为 `0x0`，**不能独立执行** | 可执行文件（`EXEC` 或 PIE `DYN`），`Entry point address` **非 0**，可直接运行 |
| 暴露接口 | JNI 函数（`Java_rs_zz_coin_FwmcApi_*`），由 Kotlin `FwmcApi` 通过 `System.loadLibrary` 加载调用 | CLI 命令行参数（如 `--daemon node --port 20260 --data-dir ...`） |
| 存放与发布位置 | `fwmc/src/main/jniLibs/<abi>/libfwmc.so`，**只打进 APK**（APK 内路径 `lib/<abi>/libfwmc.so`） | `release-dist/fwmc-<版本>-linux-<架构>-...`，**作为服务器二进制与 APK 一起发布到 Release**，不打进 APK |

发布脚本 `build-server-multiarch.sh` 会校验 `release-dist/` 下每个 `fwmc-*` 都有非 `0x0` 的可执行入口，防止误把 `libfwmc.so` 当作服务器可执行文件发布。

**服务器可执行二进制不属于源码管理**：一律不提交到 git，`release-dist/` 已在 `.gitignore` 中忽略，仅作为本地/CI 构建的发布暂存目录。**只有在后期发布 APK 时，才把 `release-dist/` 中的服务器可执行二进制与 APK 一起上传到 GitHub Release 附件**。git 源码管理中只保留打进 APK 的 JNI 动态库 `libfwmc.so`、子模块指针和发布脚本。

服务器端**仅发布 Linux** 二进制（不发布 macOS / Windows），默认包含架构 `x86_64`、`aarch64`、`armv7`、`i686`、`riscv64`。
可通过环境变量调整：

- `SERVER_ARCHES="x86_64 aarch64" ./scripts/build-release.sh`：只构建指定架构。
- `SKIP_APK=1 ./scripts/build-release.sh`：只构建服务器二进制（无 Android SDK 的机器预生成二进制时使用）。
- 交叉编译依赖宿主机对应的交叉 GCC：`aarch64-linux-gnu-gcc`、`arm-linux-gnueabihf-gcc`、`i686-linux-gnu-gcc`、`riscv64-linux-gnu-gcc`（并安装对应 rustup target）。

## 服务器端发布配置

`rust/crypto_currency/Cargo.toml` 的 `[profile.server]`：

- 继承 `release`，`opt-level = "z"`、`lto = "fat"`、`codegen-units = 1`、`strip = "symbols"`
- 构建时加 `--no-default-features` 关闭 TUI（ratatui/crossterm）
- 当前 x86_64 发布二进制约 11MB

该配置不影响 Android JNI 的 `[profile.release]` 构建（`cargo ndk ... --release --lib`）。

## 选择与部署

1. 确认目标服务器 glibc 版本：`ldd --version | head -1`。
2. 若目标 glibc 版本 ≥ 发布物名称中的版本，可使用 `glibc<ver>` 动态版；
   否则使用 `musl-static` 静态版（推荐 Debian 12 / glibc 2.36 及更老环境）。
3. 部署前校验 `sha256sum -c SHA256SUMS`，并备份旧二进制与 `ledger.sqlite`。
4. 服务器上无需编译环境或编译器，只需二进制本身。

## Android 客户端

`app` 与 `fwmc` 模块包含 4 个 ABI 的 `jniLibs`：

```
fwmc/src/main/jniLibs/
├── arm64-v8a/libfwmc.so, libzz_rs.so
├── armeabi-v7a/libfwmc.so, libzz_rs.so
├── x86/libfwmc.so, libzz_rs.so
└── x86_64/libfwmc.so, libzz_rs.so
```

发布脚本使用 `./gradlew :app:assembleRelease` 生成 universal APK，并强制检查 4 个 ABI 的两份原生库都存在，防止发布缺架构的 APK。
