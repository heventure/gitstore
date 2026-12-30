# GitStore REST API Contract (v1)

本文件定义 GitStore 客户端（Android）与缓存后端（Cloudflare Worker / Node.js）之间的冻结 REST API 契约。

- **Base URL（本地 Node 开发）**: `http://127.0.0.1:8787`（Android 模拟器为 `http://10.0.2.2:8787`）
- **Base URL（Cloudflare Workers 生产）**: 部署后获得的 `https://gitstore-api.<account>.workers.dev`
- **编码与格式**: UTF-8 JSON (`Content-Type: application/json; charset=utf-8`)
- **CORS**: 默认允许 `GET`, `OPTIONS`，`Access-Control-Allow-Origin: *`
- **时间格式**: ISO-8601 UTC 字符串，例如 `"2026-12-30T07:30:00.000Z"`
- **错误响应格式**:
  ```json
  {
    "error": "INVALID_PARAMETER",
    "message": "错误详情（中文可读说明）"
  }
  ```
- **常见响应头**:
  - `X-Cache`: `HIT` | `MISS` | `STALE` | `BYPASS`
  - `X-GitStore-Source`: `cache` | `live` | `curated_fallback`（适用于聚合/榜单接口）

---

## 枚举与常量

### `ApkStatus`
| 值 | 说明 |
|---|---|
| `COMPATIBLE_FOUND` | 找到至少一个与设备 ABI 兼容的 APK 安装包 |
| `NO_RELEASES` | 该仓库尚未发布任何 Release（或仅存在预发布且 `include_prerelease=false`） |
| `NO_APK_ASSETS` | 存在 Release，但所有检查到的 Release 中均未包含 `.apk` 文件 |
| `NO_COMPATIBLE_ABI` | 存在 `.apk` 文件，但均与当前请求指定的设备 ABI 不兼容 |

### `DetectedAbi`
`"arm64-v8a" | "armeabi-v7a" | "x86_64" | "x86" | "universal" | "unknown"`

### `ApkCompatibility`
| 值 | 说明 |
|---|---|
| `EXACT_MATCH` | 精准匹配设备主/首选 ABI（如 `arm64-v8a`） |
| `UNIVERSAL` | 通用包（`universal` / `all` / `noarch` / `fat` 或无架构标记的单个 APK） |
| `FALLBACK_COMPATIBLE` | 匹配设备次选兼容 ABI（如 `arm64-v8a` 设备回退到 `armeabi-v7a`） |
| `INCOMPATIBLE` | 与当前设备 ABI 列表不兼容（例如仅提供 `x86_64` 而设备为 ARM） |

### `RankingType`
`"top_stars" | "rising" | "recent"`

### `RankingSource`
`"cache" | "live" | "curated_fallback"`

### `SearchMode`
`"auto" | "repo" | "author"`

### `SearchKind`
`"direct_repo" | "author" | "search"`

---

## 共享数据模型

### `CategoryItem`
```ts
interface CategoryItem {
  id: string;    // "tools" | "media" | "reading" | "clients" | "privacy" | "dev"
  name: string;  // 中文分类名，如 "实用工具"
  icon: string;  // 图标标识，如 "build" | "play_circle" | "menu_book" | "forum" | "shield" | "terminal"
  count: number; // 该分类下应用数量
}
```

### `AppSummary`
```ts
interface AppSummary {
  owner: string;
  name: string;
  fullName: string;          // "owner/name"
  displayName: string;       // 展示名称
  description: string;       // 简介（无则为空字符串 ""）
  category: string;          // 分类 id
  stars: number;
  forks: number;
  language: string | null;
  avatarUrl: string | null;
  htmlUrl: string;
  latestVersion: string | null;
  hasApk: boolean;
  updatedAt: string;         // ISO-8601
  risingScore: number;       // 飙升评分（基于 star 增速与近期活跃度）
}
```

### `RankedAppSummary`
```ts
interface RankedAppSummary extends AppSummary {
  rank: number;              // 从 1 开始
  badgeText: string | null;  // 例如 "热门 #1" / "飙升 +120/天" / "刚刚更新"
}
```

### `RepoDetail`
```ts
interface RepoDetail {
  owner: string;
  name: string;
  fullName: string;
  description: string;
  stars: number;
  forks: number;
  language: string | null;
  license: string | null;
  topics: string[];
  avatarUrl: string | null;
  htmlUrl: string;
  updatedAt: string;
  createdAt: string;
  openIssues: number;
}
```

### `ApkAsset`
```ts
interface ApkAsset {
  id: number;
  name: string;
  sizeBytes: number;
  downloadUrl: string;
  downloadCount: number;
  detectedAbi: DetectedAbi;
  compatibility: ApkCompatibility;
  score: number;             // 综合适配分（越高越推荐）
  isPrerelease: boolean;
  releaseTag: string;
  publishedAt: string;
  sha256: string | null;     // 若 GitHub API digest 字段含 sha256 则提取，否则为 null
}
```

### `ReleaseSummary`
```ts
interface ReleaseSummary {
  id: number;
  tagName: string;
  name: string;
  body: string;
  publishedAt: string;
  prerelease: boolean;
  htmlUrl: string;
  apkAssets: ApkAsset[];
  totalAssetCount: number;
}
```

---

## 接口定义

### 1. 健康检查 `GET /api/health`

**响应 `200 OK`**:
```json
{
  "status": "ok",
  "service": "gitstore-api",
  "rateLimitConfigured": false,
  "timestamp": "2026-12-30T07:30:00.000Z"
}
```

---

### 2. 发现页聚合 `GET /api/discover`

返回首页精选推荐、快速飙升预览以及分类列表。优先使用缓存与精选库，秒级响应。

**响应 `200 OK`**:
```json
{
  "featured": [ /* AppSummary[] */ ],
  "risingPreview": [ /* AppSummary[] */ ],
  "categories": [ /* CategoryItem[] */ ],
  "updatedAt": "2026-12-30T07:30:00.000Z"
}
```

---

### 3. 榜单列表 `GET /api/rankings`

**查询参数**:
| 参数 | 必填 | 默认值 | 说明 |
|---|---|---|---|
| `type` | 否 | `top_stars` | `top_stars` \| `rising` \| `recent` |
| `category` | 否 | `""` | 为空表示全部分类；否则按分类 id 过滤 |
| `page` | 否 | `1` | 页码（从 1 开始，最小值 1） |
| `per_page` | 否 | `20` | 每页条数（范围 1..50） |

**响应 `200 OK`**:
```json
{
  "type": "top_stars",
  "items": [ /* RankedAppSummary[] */ ],
  "page": 1,
  "hasMore": true,
  "cachedAt": "2026-12-30T07:30:00.000Z",
  "source": "curated_fallback"
}
```

当 `type` 不是合法值时返回 `400 Bad Request`。

---

### 4. 智能搜索 `GET /api/search`

**查询参数**:
| 参数 | 必填 | 默认值 | 说明 |
|---|---|---|---|
| `q` | 是 | - | 搜索词、GitHub URL、`owner/repo` 或 `@author` |
| `mode` | 否 | `auto` | `auto` \| `repo` \| `author` |
| `page` | 否 | `1` | 页码（仅通用关键词搜索使用，最小值 1） |

**识别规则（`mode=auto`）**:
1. **直达仓库 (`direct_repo`)**：
   - `https://github.com/<owner>/<repo>`
   - `https://github.com/<owner>/<repo>/releases...`
   - `github.com/<owner>/<repo>.git`
   - `<owner>/<repo>`
2. **作者仓库 (`author`)**：
   - `mode=author`
   - `@<owner>`
   - `https://github.com/<owner>`（单段路径，排除 `explore`/`topics`/`trending`/`settings`/`orgs`/`apps`/`features`/`sponsors` 等保留路径）
3. **关键词搜索 (`search`)**：其他所有查询。

**响应 `200 OK` — Direct Repo**:
```json
{
  "kind": "direct_repo",
  "owner": "mihonapp",
  "repo": "mihon",
  "items": [ /* AppSummary[] */ ]
}
```

**响应 `200 OK` — Author**:
```json
{
  "kind": "author",
  "owner": "mihonapp",
  "items": [ /* AppSummary[] */ ]
}
```

**响应 `200 OK` — Keyword Search**:
```json
{
  "kind": "search",
  "query": "manga reader",
  "items": [ /* AppSummary[] */ ],
  "totalCount": 42,
  "page": 1
}
```

当 `q` 为空时返回 `400 Bad Request`。

---

### 5. 仓库详情与 Release APK 检查 `GET /api/repos/:owner/:repo/inspect`

**路径参数**:
- `owner`: GitHub 用户名或组织名
- `repo`: 仓库名（允许带 `.git` 后缀，后端自动去除）

**查询参数**:
| 参数 | 必填 | 默认值 | 说明 |
|---|---|---|---|
| `abi` | 否 | `arm64-v8a,armeabi-v7a` | 逗号分隔的设备 ABI 列表，按优先级从高到低排列 |
| `include_prerelease` | 否 | `false` | 是否包含 Pre-release 版本（`true` \| `false`） |

**响应 `200 OK`**:
```json
{
  "repo": {
    "owner": "mihonapp",
    "name": "mihon",
    "fullName": "mihonapp/mihon",
    "description": "Free and open source manga reader for Android",
    "stars": 14500,
    "forks": 650,
    "language": "Kotlin",
    "license": "Apache-2.0",
    "topics": ["android", "kotlin", "manga"],
    "avatarUrl": "https://avatars.githubusercontent.com/u/156540900?v=4",
    "htmlUrl": "https://github.com/mihonapp/mihon",
    "updatedAt": "2026-12-28T10:00:00.000Z",
    "createdAt": "2024-01-13T00:00:00.000Z",
    "openIssues": 120
  },
  "apkStatus": "COMPATIBLE_FOUND",
  "statusMessage": "已找到适配当前设备（arm64-v8a）的 APK 安装包。",
  "recommendedApk": {
    "id": 1001,
    "name": "mihon-arm64-v8a-v0.17.1.apk",
    "sizeBytes": 42000000,
    "downloadUrl": "https://github.com/mihonapp/mihon/releases/download/v0.17.1/mihon-arm64-v8a-v0.17.1.apk",
    "downloadCount": 85000,
    "detectedAbi": "arm64-v8a",
    "compatibility": "EXACT_MATCH",
    "score": 1000,
    "isPrerelease": false,
    "releaseTag": "v0.17.1",
    "publishedAt": "2026-12-20T12:00:00.000Z",
    "sha256": null
  },
  "latestRelease": { /* ReleaseSummary */ },
  "releases": [ /* ReleaseSummary[] */ ],
  "cachedAt": "2026-12-30T07:30:00.000Z"
}
```

**错误响应**:
- `400 Bad Request`: 非法的 `owner` / `repo` 名称
- `404 Not Found`: GitHub 仓库不存在
- `429 Too Many Requests` / `503 Service Unavailable`: 触发 GitHub 限流且无可用缓存
- `502 Bad Gateway`: 上游 GitHub API 异常

---

## ABI 识别与评分规则

文件名按小写及非字母数字分隔符进行识别（避免 `arm64` 误匹配子串）：
- `arm64-v8a`: `arm64-v8a`, `arm64`, `aarch64`, `v8a`
- `armeabi-v7a`: `armeabi-v7a`, `armeabi`, `armv7a`, `armv7`, `arm32`, `v7a`
- `x86_64`: `x86_64`, `x86-64`, `x64`, `amd64`
- `x86`: `x86`, `i686`, `i386`, `ia32`
- `universal`: `universal`, `all`, `noarch`, `fat`, `multi`
- `unknown`: 未检测到任何架构关键字（当 Release 中仅有无架构标记的 APK 时，视为 `UNIVERSAL` 兼容）

评分优先级（高到低）：
1. 稳定版高于预发布版（当 `include_prerelease=true` 时，稳定版额外加分）
2. `EXACT_MATCH`（匹配主 ABI > 匹配次 ABI） > `UNIVERSAL` > `FALLBACK_COMPATIBLE` > `INCOMPATIBLE`
3. Release 发布时间越新分越高（`latestRelease` 优先）
4. `debug` / `unsigned` 文件略微降权；`release` 略微加权

---

## 缓存与限流策略

- **二级/回退缓存**: 内存 TTL `Map` + 可选 Cloudflare KV（绑定名 `CACHE_KV`）。
- **默认 TTL**:
  - Discover / Rankings: 10 分钟（Stale 上限 24 小时）
  - Search / Author: 5 分钟（Stale 上限 1 小时）
  - Repo Inspect: 5 分钟（Stale 上限 6 小时）
- **限流降级**:
  - 当上游 GitHub 返回 `403`（`X-RateLimit-Remaining: 0`）或 `429` 时：
    - 优先返回过期但仍可用的 Stale 缓存（`X-Cache: STALE`）；
    - Rankings / Discover 降级至内置精选库 `curated_fallback`；
    - Search 降级至精选库本地匹配；
    - Inspect 若有 Stale 缓存则返回 `STALE`，否则返回 `429` / `503` 及中文提示（建议配置 `GITHUB_TOKEN`）。
