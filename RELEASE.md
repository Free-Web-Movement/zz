# 发布构建说明

## 发布物

运行 `./scripts/build-release.sh`，输出到 `release-dist/`：

| 发布物 | 说明 |
|---|---|
| `zz-<版本>-android-universal.apk` | Android 客户端，单一 APK 包含全部 4 种 ABI：`arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64`；构建脚本会校验 `libfwmc.so` 与 `libzz_rs.so` 均在包内 |
| `fwmc-<版本>-linux-x86_64-glibc<ver>` | Linux x86_64 glibc 动态链接版；`<ver>` 为二进制实际要求的最高 GLIBC 版本（例如在 Ubuntu 24.04+ 构建为 `glibc2.39`） |
| `fwmc-<版本>-linux-x86_64-musl-static` | Linux x86_64 musl 静态版；无 glibc 依赖，可在任意 glibc 版本环境运行（含 Debian 12 glibc 2.36 及更老系统） |
| `SHA256SUMS` | 全部发布物校验和 |

服务器端**仅发布 Linux** 二进制（不发布 macOS / Windows）。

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
