<p align="center">
  <img src="icon.png" width="120" alt="MioLockKill">
</p>

<h1 align="center">MioLockKill</h1>

<p align="center">
  <b>Android 应用锁与防护工具</b><br>
  应用冻结 / 隔离 · 可疑弹窗拦截 · 设备所有者防护 · 内核级防格机
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-Future--20-2f6feb?style=flat-square" alt="version">
  <img src="https://img.shields.io/badge/license-Apache--2.0%20%2F%20AGPL--3.0-3fb950?style=flat-square" alt="license">
  <img src="https://img.shields.io/badge/minSdk-26-8957e5?style=flat-square" alt="minSdk">
  <img src="https://img.shields.io/badge/targetSdk-37-1f6feb?style=flat-square" alt="targetSdk">
  <img src="https://img.shields.io/badge/package-mio.lock.kill-f0883e?style=flat-square" alt="package">
</p>

---

> **声明**
> 本项目仅用于个人设备的安全防护研究，请勿用于未经授权的设备。

## 目录

- [功能](#功能)
- [目录结构](#目录结构)
- [构建](#构建)
- [许可](#许可)
- [已知问题](#已知问题)
- [鸣谢](#鸣谢)

## 功能

| 模块 | 说明 |
| :--- | :--- |
| 防护 | 应用冻结 / 隔离、可疑弹窗拦截、无障碍覆盖检测 |
| 扫描 | 应用风险扫描、病毒特征匹配 |
| 工具箱 | KPM 内核模块、Shizuku / 无线调试、设备所有者、iApp 静态解密、NCM 转换 |
| 设备所有者 | 通过系统 `DevicePolicyManager` 与自有组件实现 |
| 内核防护 | 防格机（KPM 模块） |

设备所有者能力全部通过系统 `DevicePolicyManager` 与自有组件
`mio.lock.kill.admin.DaReceiver` 实现，不对外提供任何跨应用权限接口。

## 目录结构

```
app/               主应用（mio.lock.kill）
randomizer/        包名随机化 / 重签名
randomizer-demo/   随机化示例
stellar/           Stellar 特权框架
miozhi/            澪栀（另一个独立应用 mio.lock.zhi）
LICENSES/          许可证全文
NOTICE.md          第三方组件与修改声明
icon.png           项目图标
```

> ⚠️ `miozhi/` **不随本仓库开源**（见 `.gitignore`）。
> `stellar/server/.../service/process/` 含游龙 AGPL 代码，
> 相关文件清单与修改说明见 [NOTICE.md](NOTICE.md)。

## 构建

### 环境

| 项目 | 要求 |
| :--- | :--- |
| JDK | 21 |
| Android SDK | compileSdk `android-37.2` |
| NDK | 30.0.15729638 |
| Gradle | 使用仓库自带 wrapper |

### 命令

```bash
# 调试包
./gradlew :app:assembleDebug

# 发布包
./gradlew :app:assembleRelease
```

产物：`app/build/outputs/apk/<buildType>/`

> 发布签名使用 `app/Mio1314520.p12`，如不需要可自行替换。

## 许可

| 组件 | 许可 | 说明 |
| :--- | :--- | :--- |
| MioLockKill 原创代码 | Apache-2.0 | 见 `LICENSES/Apache-2.0.txt` |
| Stellar 5.x | MPL-2.0 | 以库形式使用；`stellar/` 中来自 Stellar 的部分基本原样保留，个别文件有适配修改并在文件头标注 |
| **游龙安全护盾 / 游龙工具** | **AGPL-3.0** | `stellar/server/.../service/process/` 下的拦截/策略模块系游龙自研代码，非上游 Stellar 所有。详见 [NOTICE.md](NOTICE.md) 与 `LICENSES/AGPL-3.0.txt` |
| Miuix KMP / Liquid Glass | Apache-2.0 | 界面基础组件与模糊材质 |
| MioKPM | GPL-3.0 | 内核防格机模块，源码 <https://github.com/MiniDrunKeer/MioKPM> |
| AndroidAppProcess | LGPL-3.0 | 以未修改的源文件形式内置 |

**已移除**：Dhizuku（GPL-3.0）的全部服务端、Provider、权限请求 Activity、DaemonService 与官方源码，
以及 InstallerX Revived 的 GPL-3.0-only 界面组件 `FloatingBottomBar`、`DragGestureInspector`。
底部悬浮栏已改为本项目自研的 `MiuixFloatingBottomBar`。

> 注：`ui/miuix/liquid/` 下仍有同名文件 `DampedDragAnimation.kt`、`InteractiveHighlight.kt`，
> 但它们改编自 `Kyant0/AndroidLiquidGlass`（Apache-2.0），不是 InstallerX 的 GPL 代码。

详细说明见 [NOTICE.md](NOTICE.md)。

## 已知问题

- `miozhi/`（澪栀，另一个独立应用）未随本仓库开源。`app` 模块不依赖它，
  仅 `settings.gradle` 中保留了 `include ':miozhi'` 一行；
  如不需要可自行删除该行及 `miozhi/` 目录。
- 涉及游龙代码的部分按 AGPL-3.0 授权，详见 [NOTICE.md](NOTICE.md)。

## 鸣谢

- [Stellar](https://github.com/roro2239/Stellar) — roro2239 / RoRo Studio，特权框架（MPL-2.0）
- [游龙安全护盾](https://github.com/iill392/youlong-security) — 游龙，拦截 / 策略模块（AGPL-3.0）
- [MioKPM](https://github.com/MiniDrunKeer/MioKPM) — 内核防格机模块（GPL-3.0）
- [Miuix KMP](https://github.com/top-yukonga/miuix-kmp) — 界面基础组件（Apache-2.0）
- [KernelPatch](https://github.com/bmax121/KernelPatch) — bmax121，内核补丁框架

---

<p align="center">
  <sub>Mio · Future-20</sub>
</p>
