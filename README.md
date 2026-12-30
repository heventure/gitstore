# GitStore

GitStore 是一款面向 **GitHub 开源 Android 应用** 的轻量级应用商店（App Market）。它把分散在 GitHub 各个仓库的 Release APK 聚合成清晰、可浏览、可校验架构的应用市场体验，并提供零运行时依赖的缓存后端（支持 Cloudflare Workers 与本地 Node.js 运行）。

---

## 架构概览

```mermaid
flowchart LR
    A["Android 客户端<br/>(Kotlin + Jetpack Compose)"] -->|REST API| B["缓存后端 gitstore-api<br/>(Cloudflare Worker / Node.js)"]
    B -->|REST v3 + Token| C["GitHub API"]
    B -.->|可选 KV / Cache API / 内存 TTL| D["缓存层 & 精选库"]
    A -.->|后端不可用 / 直连模式 + PAT| C
```

- **默认模式（推荐）**：Android 客户端请求缓存后端（`gitstore-api`），享受统一缓存、限流保护、精选库降级与更快的发现/榜单响应。
- **直连回退模式**：即使尚未部署后端，或网络无法访问自建服务，客户端也会自动回退或支持手动切换至 **直连 GitHub API 模式**（可填写个人 PAT，将速率限制从 60 次/小时提升至 5,000 次/小时）。

---

## 核心特性

- **智能搜索与直达解析**
  - 直接粘贴 GitHub 仓库链接（如 `https://github.com/owner/repo`、`/releases/tag/...`、`.git`）或输入 `owner/repo`，秒级识别并跳转 APK 检查页。
  - 支持作者检索（`@owner` 或 `https://github.com/<owner>`），查看该作者名下的仓库与 APK 情况。
  - 支持关键词检索、搜索历史记录持久化与剪贴板一键粘贴。
- **Release APK 架构匹配与清晰空状态**
  - 自动识别 `arm64-v8a`、`armeabi-v7a`、`x86_64`、`x86`、`universal` 等架构标记，并结合当前设备 `Build.SUPPORTED_ABIS` 进行评分推荐。
  - 明确区分并提示 4 种状态：`COMPATIBLE_FOUND`（找到适配包）、`NO_RELEASES`（尚未发布 Release）、`NO_APK_ASSETS`（Release 中无 APK 文件）、`NO_COMPATIBLE_ABI`（存在 APK 但不适配当前设备架构）。
  - 支持查看全部历史版本、APK 变体及 Release Notes，可按需开启包含预发布版本（Pre-release）。
- **发现、榜单、快速飙升与精选库**
  - 内置覆盖工具、影音、阅读、客户端、隐私、开发等分类的高质量开源 Android 应用精选库。
  - 提供 **高星榜**、**快速飙升**（综合星标增速与活跃度）、**近期更新** 三类榜单与分类筛选。
  - GitHub 触发限流（403/429）时自动回退至 Stale 缓存或内置精选库，保证核心页面可用。
- **下载、校验与安装**
  - OkHttp 流式下载并实时计算 SHA-256 摘要，支持任务进度显示、安装与本地文件清理。
  - 通过 `FileProvider` 调起系统安装器，并内置未知来源安装权限（`REQUEST_INSTALL_PACKAGES`）引导。
- **直连模式与 PAT 配置**
  - 设置页支持动态修改后端 URL 并测试连通性、开关直连 GitHub 模式、安全输入 GitHub PAT，以及查看当前设备 ABI 诊断信息。

---

## 目录结构

```text
gitstore/
├── android/                  # 原生 Android 应用 (Kotlin + Jetpack Compose + Material 3)
├── backend/                  # 零运行时依赖 TypeScript 后端 (Cloudflare Worker + Node.js)
├── docs/
│   └── API_CONTRACT.md       # 冻结的 REST API 契约文档 (v1)
├── .github/workflows/
│   ├── android-build.yml     # Android 单测、Debug APK 构建与 Tag Release 发布
│   └── backend-ci.yml        # Backend TypeScript 类型检查与单元测试 (Node 22 / 24)
└── .gitignore
```

接口字段与错误码详情请参阅 [docs/API_CONTRACT.md](docs/API_CONTRACT.md)。

---

## 快速开始

### 1. 迁移为独立目录 / Git 仓库

如果你希望把 `gitstore` 拆分为独立项目并推送到自己的 GitHub 仓库：

```bash
mv <当前路径>/gitstore ~/Projects/gitstore
cd ~/Projects/gitstore
git init
git add .
git commit -m "chore: initial GitStore import"
```

### 2. 本地零依赖运行后端（Node.js）

后端采用 Node 原生支持的 erasable TypeScript 语法编写（`engines.node >= 22.18.0`，推荐 Node 24 / 26），无需预先 `npm install` 即可直接启动和运行测试：

```bash
cd backend

# 启动本地服务（默认监听 http://127.0.0.1:8787）
node src/node-server.ts

# 可选：自定义端口与 GitHub Token（提升 API 限额至 5000 次/小时）
PORT=8787 GITHUB_TOKEN=ghp_xxx node src/node-server.ts

# 运行单元测试
node --test test/*.test.ts
```

如需运行完整的 TypeScript 类型检查或使用 `npm` 脚本：

```bash
cd backend
npm install
npm run typecheck
npm test
```

> 提示：Android 模拟器访问宿主机本地服务时，默认后端地址为 `http://10.0.2.2:8787/`；真机调试请填写宿主机局域网 IP（例如 `http://192.168.1.10:8787/`）。

### 3. 部署后端到 Cloudflare Workers

```bash
cd backend
npm install

# 登录 Cloudflare（首次使用）
npx wrangler login

# 配置 GitHub Token Secret（强烈推荐，避免触发 60 次/小时限流）
npx wrangler secret put GITHUB_TOKEN

# 部署 Worker
npx wrangler deploy
```

部署完成后，将获得的 `https://gitstore-api.<your-subdomain>.workers.dev` 填入 Android 客户端设置中的“后端 API 地址”。

可选启用 KV 持久化缓存：

```bash
npx wrangler kv namespace create CACHE_KV
```

随后按 `backend/wrangler.jsonc` 中的注释取消 `kv_namespaces` 配置并填入返回的 `id`，再执行 `npm run cf-typegen` 与 `npx wrangler deploy`。

### 4. 构建 Android APK

#### 方式 A：通过 GitHub Actions 云端构建（推荐，无需本地 Android SDK）

1. 将本项目推送至你的 GitHub 仓库（确保仓库包含 `.github/workflows/android-build.yml`）。
2. 进入仓库 **Actions** 页面，等待 **Android Build** 工作流完成（也可手动触发 `workflow_dispatch`）。
3. 在对应运行记录的 **Artifacts** 中下载 `gitstore-debug-apk`，解压即可得到 `app-debug.apk`。

**发布 Release 版本（可选自动签名）**：

推送 `v*` 标签（例如 `git tag v1.0.0 && git push origin v1.0.0`）会自动触发 `release` 任务，构建 Release APK 并创建 GitHub Release。

如需自动签名正式包，请在 GitHub 仓库 **Settings → Secrets and variables → Actions** 中配置以下 Secrets：

| Secret 名称 | 说明 |
|---|---|
| `KEYSTORE_BASE64` | 签名 Keystore 文件的 Base64 编码字符串 |
| `KEYSTORE_PASSWORD` | Keystore 密码 |
| `KEY_ALIAS` | 签名密钥别名 |
| `KEY_PASSWORD` | 密钥密码 |

未配置上述 Secrets 时，工作流仍会正常构建并上传未签名的 `GitStore-<tag>-unsigned.apk`。

#### 方式 B：本地构建

环境要求：**JDK 17**、**Android SDK（compileSdk 35）**、**Gradle 8.11.1**（或直接用 Android Studio 打开 `android/` 目录）：

```bash
cd android
gradle testDebugUnitTest --stacktrace
gradle assembleDebug --stacktrace
```

产物路径：`android/app/build/outputs/apk/debug/app-debug.apk`。

可通过 `android/local.properties` 中的 `gitstore.backend.url` 或 Gradle 参数 `-PGITSTORE_BACKEND_URL=https://your-worker.workers.dev/` 在构建时自定义默认后端地址（默认为 `http://10.0.2.2:8787/`）。

---

## 开源许可

本项目基于 [MIT License](LICENSE) 开源。

---

## 常见问题

- **为什么有的仓库提示没有 APK？**
  部分 GitHub 仓库仅托管源码或仅发布桌面端/Pre-release 资产。GitStore 会明确区分 `NO_RELEASES`、`NO_APK_ASSETS` 与 `NO_COMPATIBLE_ABI`，并提供直达 GitHub 页面查看源码/发布物的按钮。
- **遇到 GitHub API 限流（403 / 429）怎么办？**
  匿名请求限制为 60 次/小时。部署后端时配置 `GITHUB_TOKEN` Secret，或在 Android 客户端开启直连模式并填入个人只读 PAT，即可提升至 5,000 次/小时。
