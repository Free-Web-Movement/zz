# AGENTS.md — Android 客户端编码规则

本文件定义 AI 编码助手在本项目（Android 手机端，ZZ App）中必须遵守的规则。

---

## 项目定位

ZZ App 是 FreeWebMovement 网络的一个**平等 P2P 节点**，与桌面/服务器地位相同。UI 为 Jetpack Compose，
Rust Core（`zz-rust-mod-crypto-currency`）通过 JNI（`rs.zz.coin.FwmcApi`）提供全部能力。

## 架构职责（Rust 仓库同步约定）

- **aex = P2P 通用底层**，**fwmc（Rust）= 应用层**。消息、聊天、连接记录等应用业务全在 fwmc 层，
  aex 只做通用 P2P 传输。Android 只通过 `FwmcApi` JNI 调用 fwmc，不得绕过后端逻辑。
- 详见 Rust 仓库 `AGENTS.md` 与 `docs/P2P_NETWORK_LAYERING.md`（`zz-rust-mod-crypto-currency/`）。

## 数据目录布局（固定）

`<FWMC_DIR>`（即 `fwmc/`）下的一级子目录固定为 **2 个**：

```text
fwmc/
├── node/                ← 节点运行数据（--data-dir <root>/node）
│   ├── addresses.json   ← 地址列表 + default（当前节点地址）
│   ├── address.json     ← 当前默认地址的钱包（运行使用）
│   ├── ledger.sqlite
│   └── node.log
└── users/               ← 按地址存放全部用户数据
    └── <address>/
        ├── wallet.json  ← 钱包
        ├── wallet.name  ← 钱包显示名（可选）
        ├── account.json
        ├── profile.enc
        ├── auth.json
        ├── profile.json
        ├── chat.json
        └── images/
```

- 钱包/账号/资料/聊天/图片全部在 `users/<address>/` 内，不再有独立的
  `wallets/`、`accounts/` 子目录。
- 禁止 `fwmc/fwmc`、`fwmc/node/fwmc` 等重复 `fwmc` 层级。
- Android 本地数据根为 `<filesDir>/fwmc`，其下同样遵循该布局。

## epoch 切换逻辑（与 Rust 仓库同步约定）

权威定义在 Rust 仓库 `zz-rust-mod-crypto-currency/AGENTS.md` → `### epoch 切换逻辑`，
细则见其 `docs/EPOCH_VS_TICK_WITNESS.md` 与 `docs/EPOCH_DISTRIBUTION_CONSENSUS.md`。
**改动任一侧都必须同步另一侧。**

要点（Android 侧不得违背）：

1. **`epoch` = 已成功结算次数**。`0` = 从未结算；结算 1 次后为 `1`，依此类推。
   它是**节点本地计数器**，**不参与节点间同步**——手机与服务器的 epoch 各自独立推进，
   只要各自满足切换条件就会各自 +1，**不要**把两端 epoch 不一致当成 bug，
   也不要在 Android 侧做任何 epoch 补偿/对齐逻辑。
2. **正在收集证据的 epoch = `epoch + 1`**（待结算 epoch）。`tick_rings` 快照、
   `witness_tick_record`、进行中的活动环都用这个编号。
3. **生产 tick = 15 分钟 / 96 tick 每天**，只在 **00:00（UTC+8）** 切换，
   墙上时间与 epoch 编号无关，禁止用 slot 推导 epoch。
4. **切换需 96 tick + 地址 92/96（基本规则，不得修改）**：
   0 点必须已过满 **96 个 tick**；只有在本 epoch 96 个 tick 中
   `witness_tick_record ≥ 92` 的地址才写入 epoch 见证环并参与分币，
   `< 92` 的地址排除。任一不满足则 epoch 不变、不分币。
5. **每 tick 轮转**：活动环 → 静态环，候选环 → 活动环，并记录该 tick 的静态环快照。
6. **零点无条件清空重算（用户明确要求，覆盖旧「保留重试」语义）**：跨 00:00 时，
   无论是否满 96 tick、无论结算成功或失败，一律清空当日全部 tick 证据
   （内存 `tick_rings` + `tick` 表 + `witness_tick_record`），次日从 0 重新收集；
   保留 `epoch_chain_seed`（上一已提交区块 hash）作为跨 epoch 链衔接锚点。
   活动环 / 锁定环作为「当前 tick 工作环」保留，供新一天 tick 1 产出快照。
7. **零点执行序列（不可跳步/换序）**：保存静态环到 witness rings 列表 →
   **币的分发（同步区块链生成 + 全网互验，通过才保存）** → 删除 witness rings 记录
   （未达门槛或分发失败也执行第 6 条清空，不做同日重试）。
8. **分币不是本地写库**：要求全网相互校验后才落库。Android 侧展示的
   epoch/分币结果以 fwmc 返回为准，不得本地推算。

## 连接列表数据结构（`FwmcApi.getConnections()` → `peers`）

服务端 `/api/connections` 返回统一对端连接数组 `peers`，每个对端节点一条记录：

```json
{
  "node_id": "FWMC:Zz:...",
  "wallet_addr": "FWMC:Zz:...",
  "ip": "198.18.0.1:20261",
  "all_ips": ["198.18.0.1:20261", "192.168.3.56:20261", "172.17.0.1:20261"],
  "inbound":  { "remotePort": 59702, "localPort": 20260 },
  "outbound": { "remotePort": 20261, "localPort": 20261 },
  "connected": false
}
```

规则：
1. **peer 唯一性 = node_id + `ip:listen_port`**；`ip`/`all_ips` 一律是完整 `ip:port`。
   P2P 是服务对服务，不是 IP 对 IP。
2. `inbound`/`outbound` 是端口对 `{ remotePort, localPort }`，不含 IP。
3. **`connected = inbound 与 outbound 都存在`**（数据填满 = P2P 成功）。
   **数据没填满 = P2P 失败**——失败节点后期再处理，当前只记录与判定。

### Android UI 消费约定

- 「节点连接情况」界面（`ConnectionsScreen`）按 `peers` 渲染统一连接行：
  - 每行 = 一个对端节点：`wallet_addr`（短地址）、`ip`（最重要监听地址）、`connected` 状态标记。
  - 每行地址旁有**聊天按钮**：点击后切到聊天 tab（Sessions）并打开与该节点 `wallet_addr` 的正常聊天。
  - `connected=true` 显示为已连接，`connected=false` 显示为未连接/失败标记。
- **聊天入口形态（用户明确要求）**：在节点连接行地址边上添加聊天按钮，点击后进入聊天页。
- i18n 一律走 `AppStrings` / `StringsZh` / `StringsEn`（`ui/i18n/`），禁止硬编码用户可见文案。
- 依赖仅用 core material3 图标（如 `Icons.Filled.Send`），不引入 icons-extended。

## 聊天通讯前提

**聊天（手机 UI ↔ 网页 UI）的前提是 P2P 双向连接先打通**（两端互为 inbound + outbound，`connected=true`）。
当前 Rust 侧存在回环缺陷（回连目标可能算成本机自己），可能使 `connected=false`——修复在 Rust 仓库，
Android 侧按 `connected` 如实展示，不做补偿逻辑。

## 测试

- 本机多节点模拟：Rust 侧 `fwmc --daemon node --name X --port N --data-dir DIR [--seeds ip:port]`，
  需设 `AEX_ALLOW_LOOPBACK=1`。
- Android 真机：serial `RFCN205LJWM`；adb `/disk2vm/Android/Sdk/platform-tools/adb`；
  APK 用 `./gradlew :app:assembleDebug` + `adb install -r` 部署。
- 编译检查：`./gradlew :app:compileDebugKotlin`。
- **JNI 底层库 `libfwmc.so` 重建**（Rust 侧改动后必须重做，否则 APK 里的 native 代码仍是旧的）：
  在 Rust 仓库 `zz-rust-mod-crypto-currency/` 下执行
  ```bash
  export ANDROID_NDK_HOME=/disk2vm/Android/Sdk/ndk/29.0.13599879
  cargo ndk -t arm64-v8a -t armeabi-v7a -t x86 -t x86_64 -o <本仓库>/fwmc/src/main/jniLibs build --release --lib
  ```
  即 4 个 ABI 的 `fwmc/src/main/jniLibs/<abi>/libfwmc.so` 由该命令生成。

## 提交规则（PR-only）

- **所有提交都必须以 Pull Request 形式提交**，先推送到独立分支再创建 PR 合并到 `main`。
- **禁止直接 `git push` 到 `main`**（包括修复、文档、子模块更新与构建产物）。
