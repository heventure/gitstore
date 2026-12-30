export const APK_STATUS = {
  COMPATIBLE_FOUND: "COMPATIBLE_FOUND",
  NO_RELEASES: "NO_RELEASES",
  NO_APK_ASSETS: "NO_APK_ASSETS",
  NO_COMPATIBLE_ABI: "NO_COMPATIBLE_ABI",
} as const;

export type ApkStatus = (typeof APK_STATUS)[keyof typeof APK_STATUS];

export const DETECTED_ABI = {
  ARM64_V8A: "arm64-v8a",
  ARMEABI_V7A: "armeabi-v7a",
  X86_64: "x86_64",
  X86: "x86",
  UNIVERSAL: "universal",
  UNKNOWN: "unknown",
} as const;

export type DetectedAbi = (typeof DETECTED_ABI)[keyof typeof DETECTED_ABI];

export const APK_COMPATIBILITY = {
  EXACT_MATCH: "EXACT_MATCH",
  UNIVERSAL: "UNIVERSAL",
  FALLBACK_COMPATIBLE: "FALLBACK_COMPATIBLE",
  INCOMPATIBLE: "INCOMPATIBLE",
} as const;

export type ApkCompatibility = (typeof APK_COMPATIBILITY)[keyof typeof APK_COMPATIBILITY];

export const RANKING_TYPE = {
  TOP_STARS: "top_stars",
  RISING: "rising",
  RECENT: "recent",
} as const;

export type RankingType = (typeof RANKING_TYPE)[keyof typeof RANKING_TYPE];

export const RANKING_SOURCE = {
  CACHE: "cache",
  LIVE: "live",
  CURATED_FALLBACK: "curated_fallback",
} as const;

export type RankingSource = (typeof RANKING_SOURCE)[keyof typeof RANKING_SOURCE];

export const SEARCH_MODE = {
  AUTO: "auto",
  REPO: "repo",
  AUTHOR: "author",
} as const;

export type SearchMode = (typeof SEARCH_MODE)[keyof typeof SEARCH_MODE];

export const SEARCH_KIND = {
  DIRECT_REPO: "direct_repo",
  AUTHOR: "author",
  SEARCH: "search",
} as const;

export type SearchKind = (typeof SEARCH_KIND)[keyof typeof SEARCH_KIND];

export interface CategoryItem {
  id: string;
  name: string;
  icon: string;
  count: number;
}

export interface AppSummary {
  owner: string;
  name: string;
  fullName: string;
  displayName: string;
  description: string;
  category: string;
  stars: number;
  forks: number;
  language: string | null;
  avatarUrl: string | null;
  htmlUrl: string;
  latestVersion: string | null;
  hasApk: boolean;
  updatedAt: string;
  risingScore: number;
}

export interface RankedAppSummary extends AppSummary {
  rank: number;
  badgeText: string | null;
}

export interface DiscoverResponse {
  featured: AppSummary[];
  risingPreview: AppSummary[];
  categories: CategoryItem[];
  updatedAt: string;
}

export interface RankingsResponse {
  type: RankingType;
  items: RankedAppSummary[];
  page: number;
  hasMore: boolean;
  cachedAt: string;
  source: RankingSource;
}

export interface DirectRepoSearchResponse {
  kind: "direct_repo";
  owner: string;
  repo: string;
  items: AppSummary[];
}

export interface AuthorSearchResponse {
  kind: "author";
  owner: string;
  items: AppSummary[];
}

export interface KeywordSearchResponse {
  kind: "search";
  query: string;
  items: AppSummary[];
  totalCount: number;
  page: number;
}

export type SearchResponse =
  | DirectRepoSearchResponse
  | AuthorSearchResponse
  | KeywordSearchResponse;

export interface RepoDetail {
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

export interface ApkAsset {
  id: number;
  name: string;
  sizeBytes: number;
  downloadUrl: string;
  downloadCount: number;
  detectedAbi: DetectedAbi;
  compatibility: ApkCompatibility;
  score: number;
  isPrerelease: boolean;
  releaseTag: string;
  publishedAt: string;
  sha256: string | null;
}

export interface ReleaseSummary {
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

export interface RepoInspectResponse {
  repo: RepoDetail;
  apkStatus: ApkStatus;
  statusMessage: string;
  recommendedApk: ApkAsset | null;
  latestRelease: ReleaseSummary | null;
  releases: ReleaseSummary[];
  cachedAt: string;
}

export interface HealthResponse {
  status: "ok";
  service: "gitstore-api";
  rateLimitConfigured: boolean;
  timestamp: string;
}

export interface ErrorResponse {
  error: string;
  message: string;
}

export interface RawGitHubRepo {
  id?: number;
  name: string;
  full_name: string;
  owner: {
    login: string;
    avatar_url?: string | null;
  };
  description?: string | null;
  stargazers_count?: number;
  forks_count?: number;
  language?: string | null;
  license?: {
    spdx_id?: string | null;
    name?: string | null;
  } | null;
  topics?: string[];
  html_url?: string;
  updated_at?: string;
  pushed_at?: string;
  created_at?: string;
  open_issues_count?: number;
  archived?: boolean;
  fork?: boolean;
}

export interface RawGitHubAsset {
  id: number;
  name: string;
  size: number;
  browser_download_url: string;
  download_count?: number;
  content_type?: string;
  digest?: string | null;
}

export interface RawGitHubRelease {
  id: number;
  tag_name: string;
  name?: string | null;
  body?: string | null;
  published_at?: string | null;
  created_at?: string | null;
  prerelease?: boolean;
  draft?: boolean;
  html_url?: string;
  assets?: RawGitHubAsset[];
}

export interface KVStoreLike {
  get(key: string): Promise<string | null>;
  put(key: string, value: string, options?: { expirationTtl?: number }): Promise<void>;
}

export interface ExecutionContextLike {
  waitUntil(promise: Promise<unknown>): void;
}

export interface GitStoreEnv {
  GITHUB_TOKEN?: string;
  CACHE_KV?: KVStoreLike;
}

export type CacheStatus = "HIT" | "MISS" | "STALE" | "BYPASS";
