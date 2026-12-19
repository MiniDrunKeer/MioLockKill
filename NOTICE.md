# 开源许可说明 / NOTICE

本文件汇总 MioLockKill 及其第三方组件的许可情况。许可全文位于 `LICENSES/`。

## 一、本项目

`mio.lock.kill.*` 下的原创代码以 **Apache License 2.0** 授权。
带独立 SPDX 声明的文件以其自身声明为准。

## 二、第三方组件

| 组件 | 位置 | 许可 | 处理方式 |
| --- | --- | --- | --- |
| Stellar（https://github.com/roro2239/Stellar） | `stellar/`、`dev.stellar.*`、`roro.stellar.*` | MPL-2.0 | `stellar/` 中来自 Stellar 的部分为原样使用；**其中 `stellar/server/.../service/process/` 一整套拦截/策略模块系游龙自研代码（见下条），不属于上游 Stellar**，该部分按 AGPL-3.0 授权。另 `miozhi/` 目录内 `PairingContext.kt` 为修改版（精简接口、补充中文注释），已在文件头按 MPL-2.0 §3.1 标注修改说明，许可全文见 `miozhi/LICENSES/MPL-2.0.txt` |
| **游龙安全护盾 / 游龙工具**（https://github.com/iill392/youlong-security，包名 `com.youlong.hd`、`com.youlong.tool`） | `stellar/server/src/main/kotlin/roro/stellar/server/service/process/` 及 `.../process/policy/` | **AGPL-3.0** | 游龙自研的拦截/策略模块（上游 Stellar 无此模块，系游龙 2026-10-31 新增）。MioLockKill 移植自游龙 9.9.x（该版本缺少后续检测逻辑），仅做包名适配。**该模块随 `:server` 编入主应用**，按 AGPL-3.0 授权，完整许可见 `LICENSES/AGPL-3.0.txt`。涉及文件见下「游龙代码清单」 |
| Miuix KMP | 依赖 `top.yukonga.miuix.kmp` | Apache-2.0 | 直接依赖 |
| Liquid Glass | `com.rosan.installer.ui.library.liquid` 等 | Apache-2.0 | 保留原版权声明 |
| MioKPM | 内核模块 | GPL-3.0 | 魔改自蓝昼 KPM，源码：https://github.com/MiniDrunKeer/MioKPM |
| AndroidAppProcess | `com.rosan.app_process.*` | LGPL-3.0 | 以未修改的源文件形式内置 |

## 三、已移除的组件
## 游龙代码清单

下列文件为游龙安全护盾（YouLong Security Shield）自研的拦截/策略模块，
按 **AGPL-3.0** 授权。文件位置：`stellar/server/src/main/kotlin/roro/stellar/server/service/process/`

| 文件 | 行数 |
| --- | ---: |
| `CommandInterceptor.kt` | 447 |
| `CommandGuard.kt` | 296 |
| `policy/ShellScriptAnalyzer.kt` | 227 |
| `CommandAlwaysAllow.kt` | 179 |
| `ProcessManager.kt` | 167 |
| `InterceptingOutputStream.kt` | 153 |
| `policy/StdinGateway.kt` | 138 |
| `policy/HardBlockRules.kt` | 80 |
| `CommandWhitelist.kt` | 47 |
| `policy/PolicyEngine.kt` | 40 |
| `policy/QuarantineDaemon.kt` | 3 |
| `policy/VolumeQuarantine.kt` | 3 |

**特征证据（游龙文案）**：

- `PolicyEngine.kt`：`"管理器自身"`、`"白名单应用"`、`"脚本超过 64KB，无法完整审计"`
- `StdinGateway.kt`：`"脚本超过大小限制，无法完整审计"`
- `HardBlockRules.kt` 文件头原样保留游龙署名与 `mio.lock.kill` 字样

**修改说明（MioLockKill 对游龙代码的改动）**：

1. 包名适配：`mio.lock.kill` / 对应上游游龙的 `com.youlong.hd`、`com.youlong.tool`
2. 版本对应：本仓库所含为**游龙 9.9.x**（缺少游龙后续版本新增的检测逻辑）
3. 未对实现做重构，保留原逻辑

每个受影响文件顶部均已加注 AGPL-3.0 版权声明与修改说明。

**关于传染性的说明**：该模块由 `:server` 模块编译，并被 `app` 模块
`implementation project(':server')` 引入，**已编入主应用 APK**；
按 AGPL-3.0，本仓库整体对外提供的源码须遵守 AGPL-3.0 的条款。


以下组件在当前版本中**已完整删除**，代码树中不再包含其源文件：

- **Dhizuku**（GPL-3.0）：服务端 `com.rosan.dhizuku.*`、AIDL、Provider、
  权限请求 Activity、DaemonService、`Dhizuku-API` 依赖，以及对外暴露的
  `permission.API` 签名权限。
- **InstallerX Revived 界面组件**（GPL-3.0-only）：已移除 GPL 版本的
  `FloatingBottomBar`、`DragGestureInspector`；底部悬浮栏已改为本项目自研实现
  `MiuixFloatingBottomBar`。

  > 注：`ui/miuix/liquid/` 下仍有同名文件 `DampedDragAnimation.kt`、
  > `InteractiveHighlight.kt`，但它们**不是 InstallerX 的 GPL 代码**，
  > 而是改编自 `Kyant0/AndroidLiquidGlass`（Apache-2.0），文件头已注明
  > 来源与 SPDX 标识。此前「已移除」的表述容易引起误解，特此更正。

## 四、设备管理员

设备所有者 / 管理员能力仅通过系统 `DevicePolicyManager` 与自有组件
`mio.lock.kill.admin.DaReceiver` 使用，不实现任何第三方权限框架的接口、协议或 Binder 通道。
