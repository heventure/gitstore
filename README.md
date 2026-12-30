# GitStore

**一个从 GitHub 下载 Android 应用的应用市场。**

很多优秀的开源 Android 应用只在 GitHub 上发布，不上架应用商店。GitStore 帮你找到它们，自动挑选适合你手机的安装包，一键下载安装。

[![Release](https://img.shields.io/github/v/release/heventure/gitstore?label=最新版本)](https://github.com/heventure/gitstore/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

---

## 下载

前往 [**Releases 页面**](https://github.com/heventure/gitstore/releases/latest) 下载最新的 `GitStore-xxx.apk`，在手机上打开安装即可。

- 系统要求：**Android 8.0 及以上**
- 首次安装时，如果系统提示「禁止安装未知来源应用」，请按提示允许浏览器（或文件管理器）安装应用。

---

## 能做什么

### 🔍 搜索任意 GitHub 应用
- 直接**粘贴 GitHub 链接**（例如 `https://github.com/JunkFood02/Seal`），立即查看能否安装
- 输入 `作者/仓库名`（例如 `mihonapp/mihon`）
- 输入 `@作者名`，查看这个作者发布的所有应用
- 或者直接输入关键词，比如「漫画」「音乐」「下载器」

### 📦 自动挑选适合你手机的安装包
同一个应用在 GitHub 上常常有好几个 APK（`arm64-v8a`、`armeabi-v7a`、`universal`……），普通用户很难分清。GitStore 会读取你手机的处理器架构，**自动推荐最合适的那一个**。

如果某个项目没法安装，GitStore 也会清楚地告诉你原因：

| 提示 | 含义 |
|---|---|
| ✅ 已找到适配的安装包 | 可以直接下载安装 |
| 该仓库暂未发布任何 Release | 作者还没有发布过可下载的版本 |
| Release 中未包含 APK 安装包 | 作者只发布了源码或其他平台的文件 |
| 安装包不适配当前设备 | 有 APK，但不支持你手机的处理器 |

### 🏆 发现好应用
- **精选推荐**：人工挑选的高质量开源应用，涵盖工具、影音、阅读、通讯、隐私、开发等分类
- **高星榜**：GitHub 上最受欢迎的 Android 应用
- **快速飙升**：最近星标增长最快的新项目
- **近期更新**：最近有新版本发布的应用

### ⬇️ 下载与安装
- 应用内直接下载，显示实时进度
- 下载完成后一键调起系统安装
- 可查看历史版本和更新日志，按需安装旧版本或预发布版本

---

## 常见问题

**GitStore 安全吗？**
GitStore 只是帮你从 GitHub 官方地址下载应用作者发布的安装包，不会修改任何文件。下载前你可以在详情页看到仓库的星标数、作者和更新日志，自行判断是否可信。GitStore 本身完全开源，代码就在这个仓库里。

**有些应用提示「请求过于频繁」怎么办？**
GitHub 对匿名访问有次数限制。你可以在「设置」中填入自己的 GitHub 个人访问令牌（Personal Access Token，只需勾选只读公开仓库权限），即可大幅提高可用次数。令牌只保存在你的手机本地。

**为什么搜不到某个应用？**
GitStore 只能找到在 GitHub Release 中发布了 APK 的应用。如果作者只在 Google Play 或 F-Droid 发布，GitStore 是找不到的。你可以直接粘贴该项目的 GitHub 链接确认。

**怎么更新已安装的应用？**
在 GitStore 中再次打开该应用的详情页，下载并安装最新版本即可覆盖更新。

---

## 反馈与参与

- 遇到问题或有功能建议，欢迎提交 [Issue](https://github.com/heventure/gitstore/issues)
- 想推荐应用进入精选列表，也可以在 Issue 中告诉我们
- 想参与开发或自己部署后端，请阅读 [开发者文档](docs/DEVELOPMENT.md)

## 许可

GitStore 基于 [MIT License](LICENSE) 开源。应用内展示和下载的第三方应用归其各自作者所有。
