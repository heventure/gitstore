import {
  APK_COMPATIBILITY,
  APK_STATUS,
  DETECTED_ABI,
} from "./types.ts";
import type {
  ApkAsset,
  ApkCompatibility,
  ApkStatus,
  DetectedAbi,
  RawGitHubAsset,
  RawGitHubRelease,
  ReleaseSummary,
  SearchMode,
} from "./types.ts";

export type ParsedSearchInput =
  | { kind: "direct_repo"; owner: string; repo: string; releaseTag?: string }
  | { kind: "author"; owner: string }
  | { kind: "search"; query: string };

export const DEFAULT_DEVICE_ABIS: readonly string[] = ["arm64-v8a", "armeabi-v7a"];

const GITHUB_OWNER_RE = /^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$/;
const GITHUB_REPO_RE = /^[A-Za-z0-9._-]{1,100}$/;

const RESERVED_GITHUB_PATHS = new Set([
  "about",
  "advisories",
  "apps",
  "collections",
  "contact",
  "customer-stories",
  "enterprise",
  "events",
  "explore",
  "features",
  "gist",
  "issues",
  "join",
  "login",
  "marketplace",
  "new",
  "notifications",
  "orgs",
  "pricing",
  "pulls",
  "readme",
  "search",
  "security",
  "settings",
  "site",
  "sponsors",
  "team",
  "topics",
  "trending",
  "users",
]);

function stripGitSuffix(repo: string): string {
  return repo.endsWith(".git") ? repo.slice(0, -4) : repo;
}

export function isValidGitHubOwner(owner: string): boolean {
  return GITHUB_OWNER_RE.test(owner) && !RESERVED_GITHUB_PATHS.has(owner.toLowerCase());
}

export function isValidGitHubRepo(repo: string): boolean {
  const cleaned = stripGitSuffix(repo);
  if (!cleaned || cleaned === "." || cleaned === "..") {
    return false;
  }
  return GITHUB_REPO_RE.test(cleaned);
}

function parseGitHubUrl(input: string): ParsedSearchInput | null {
  let candidate = input.trim();
  const sshMatch = /^git@github\.com:([^/\s]+)\/([^/\s#?]+?)(?:\.git)?$/i.exec(candidate);
  if (sshMatch) {
    const owner = sshMatch[1] ?? "";
    const repo = stripGitSuffix(sshMatch[2] ?? "");
    if (isValidGitHubOwner(owner) && isValidGitHubRepo(repo)) {
      return { kind: "direct_repo", owner, repo };
    }
    return null;
  }

  if (/^(?:www\.)?github\.com\//i.test(candidate)) {
    candidate = `https://${candidate}`;
  }

  if (!/^https?:\/\//i.test(candidate)) {
    return null;
  }

  let parsed: URL;
  try {
    parsed = new URL(candidate);
  } catch {
    return null;
  }

  const host = parsed.hostname.toLowerCase();
  if (host !== "github.com" && host !== "www.github.com") {
    return null;
  }

  const segments = parsed.pathname
    .split("/")
    .map((s) => s.trim())
    .filter((s) => s.length > 0);

  if (segments.length === 0) {
    return null;
  }

  const owner = decodeURIComponent(segments[0] ?? "");
  if (!isValidGitHubOwner(owner)) {
    return null;
  }

  if (segments.length === 1) {
    return { kind: "author", owner };
  }

  const repo = stripGitSuffix(decodeURIComponent(segments[1] ?? ""));
  if (!isValidGitHubRepo(repo)) {
    return null;
  }

  let releaseTag: string | undefined;
  if (segments[2]?.toLowerCase() === "releases" && segments[3]?.toLowerCase() === "tag" && segments[4]) {
    releaseTag = decodeURIComponent(segments[4]);
  }

  return releaseTag
    ? { kind: "direct_repo", owner, repo, releaseTag }
    : { kind: "direct_repo", owner, repo };
}

export function classifySearchInput(rawQuery: string, mode: SearchMode = "auto"): ParsedSearchInput {
  const query = rawQuery.trim();
  if (!query) {
    return { kind: "search", query: "" };
  }

  if (mode === "author") {
    const urlResult = parseGitHubUrl(query);
    if (urlResult?.kind === "author" || urlResult?.kind === "direct_repo") {
      return { kind: "author", owner: urlResult.owner };
    }
    const stripped = query.startsWith("@") ? query.slice(1).trim() : query;
    const ownerCandidate = stripped.split("/")[0]?.trim() ?? "";
    if (isValidGitHubOwner(ownerCandidate) && !/\s/.test(stripped)) {
      return { kind: "author", owner: ownerCandidate };
    }
    return { kind: "search", query };
  }

  const urlResult = parseGitHubUrl(query);
  if (urlResult) {
    if (mode === "repo" && urlResult.kind !== "direct_repo") {
      return { kind: "search", query };
    }
    return urlResult;
  }

  if (mode === "auto" && query.startsWith("@")) {
    const owner = query.slice(1).trim();
    if (isValidGitHubOwner(owner)) {
      return { kind: "author", owner };
    }
  }

  if (!/\s/.test(query)) {
    const parts = query.split("/");
    if (parts.length === 2) {
      const owner = parts[0] ?? "";
      const repo = stripGitSuffix(parts[1] ?? "");
      if (isValidGitHubOwner(owner) && isValidGitHubRepo(repo)) {
        return { kind: "direct_repo", owner, repo };
      }
    }
  }

  return { kind: "search", query };
}

export function normalizeAbiToken(abi: string): string {
  const lower = abi.trim().toLowerCase();
  if (lower === "arm64" || lower === "aarch64" || lower === "v8a" || lower === "arm64_v8a") {
    return DETECTED_ABI.ARM64_V8A;
  }
  if (
    lower === "armv7" ||
    lower === "armv7a" ||
    lower === "arm32" ||
    lower === "v7a" ||
    lower === "armeabi" ||
    lower === "armeabi_v7a"
  ) {
    return DETECTED_ABI.ARMEABI_V7A;
  }
  if (lower === "amd64" || lower === "x64" || lower === "x86-64" || lower === "x86_64") {
    return DETECTED_ABI.X86_64;
  }
  if (lower === "i686" || lower === "i386" || lower === "ia32" || lower === "x86") {
    return DETECTED_ABI.X86;
  }
  return lower;
}

export function parseAbiList(abiParam: string | null | undefined): string[] {
  if (!abiParam || !abiParam.trim()) {
    return [...DEFAULT_DEVICE_ABIS];
  }
  const normalized = abiParam
    .split(",")
    .map((item) => normalizeAbiToken(item))
    .filter((item) => item.length > 0);
  return normalized.length > 0 ? Array.from(new Set(normalized)) : [...DEFAULT_DEVICE_ABIS];
}

export function isApkAssetName(name: string): boolean {
  const lower = name.trim().toLowerCase();
  return lower.endsWith(".apk");
}

export function detectAbiFromFilename(filename: string): DetectedAbi {
  const base = filename
    .trim()
    .toLowerCase()
    .replace(/\.apk$/, "");

  const tokens = base.split(/[^a-z0-9]+/).filter((t) => t.length > 0);
  const tokenSet = new Set(tokens);

  if (
    /(?:^|[^a-z0-9])(arm64[-_]?v8a|aarch64|arm64|v8a)(?:[^a-z0-9]|$)/.test(base)
  ) {
    return DETECTED_ABI.ARM64_V8A;
  }

  if (
    /(?:^|[^a-z0-9])(armeabi[-_]?v7a|armv7a|armv7|arm32|armeabi|v7a)(?:[^a-z0-9]|$)/.test(base)
  ) {
    return DETECTED_ABI.ARMEABI_V7A;
  }

  if (
    /(?:^|[^a-z0-9])(x86[-_]?64|x8664|amd64|x64)(?:[^a-z0-9]|$)/.test(base)
  ) {
    return DETECTED_ABI.X86_64;
  }

  if (
    /(?:^|[^a-z0-9])(x86|i686|i386|ia32)(?:[^a-z0-9]|$)/.test(base)
  ) {
    return DETECTED_ABI.X86;
  }

  if (
    tokenSet.has("universal") ||
    tokenSet.has("all") ||
    tokenSet.has("noarch") ||
    tokenSet.has("fat") ||
    tokenSet.has("multi")
  ) {
    return DETECTED_ABI.UNIVERSAL;
  }

  return DETECTED_ABI.UNKNOWN;
}

export function evaluateAbiCompatibility(
  detectedAbi: DetectedAbi,
  deviceAbis: readonly string[]
): { compatibility: ApkCompatibility; baseScore: number } {
  const normalizedDeviceAbis =
    deviceAbis.length > 0 ? deviceAbis.map(normalizeAbiToken) : [...DEFAULT_DEVICE_ABIS];

  if (detectedAbi === DETECTED_ABI.UNIVERSAL) {
    return { compatibility: APK_COMPATIBILITY.UNIVERSAL, baseScore: 850 };
  }

  if (detectedAbi === DETECTED_ABI.UNKNOWN) {
    return { compatibility: APK_COMPATIBILITY.UNIVERSAL, baseScore: 840 };
  }

  const index = normalizedDeviceAbis.indexOf(detectedAbi);
  if (index === 0) {
    return { compatibility: APK_COMPATIBILITY.EXACT_MATCH, baseScore: 1000 };
  }
  if (index > 0) {
    return {
      compatibility: APK_COMPATIBILITY.FALLBACK_COMPATIBLE,
      baseScore: Math.max(400, 700 - index * 50),
    };
  }

  return { compatibility: APK_COMPATIBILITY.INCOMPATIBLE, baseScore: -500 };
}

function extractSha256(digest: string | null | undefined): string | null {
  if (!digest) {
    return null;
  }
  const trimmed = digest.trim();
  if (trimmed.toLowerCase().startsWith("sha256:")) {
    const hash = trimmed.slice(7).trim();
    return /^[a-fA-F0-9]{64}$/.test(hash) ? hash.toLowerCase() : null;
  }
  return null;
}

function scoreFilenameModifiers(name: string): number {
  const lower = name.toLowerCase();
  let bonus = 0;
  if (/(?:^|[^a-z0-9])release(?:[^a-z0-9]|$)/.test(lower)) bonus += 15;
  if (/(?:^|[^a-z0-9])(foss|libre)(?:[^a-z0-9]|$)/.test(lower)) bonus += 5;
  if (/(?:^|[^a-z0-9])debug(?:[^a-z0-9]|$)/.test(lower)) bonus -= 100;
  if (/(?:^|[^a-z0-9])unsigned(?:[^a-z0-9]|$)/.test(lower)) bonus -= 60;
  if (/(?:^|[^a-z0-9])(nightly|canary|dev)(?:[^a-z0-9]|$)/.test(lower)) bonus -= 20;
  return bonus;
}

function toApkAsset(
  asset: RawGitHubAsset,
  release: RawGitHubRelease,
  publishedAt: string,
  releaseOrderIndex: number,
  deviceAbis: readonly string[]
): ApkAsset {
  const detectedAbi = detectAbiFromFilename(asset.name);
  const { compatibility, baseScore } = evaluateAbiCompatibility(detectedAbi, deviceAbis);
  const isPrerelease = Boolean(release.prerelease);
  const recencyBonus = Math.max(0, 120 - releaseOrderIndex * 10);
  const stabilityBonus = isPrerelease ? 0 : 80;
  const filenameBonus = scoreFilenameModifiers(asset.name);
  const score = baseScore + recencyBonus + stabilityBonus + filenameBonus;

  return {
    id: asset.id,
    name: asset.name,
    sizeBytes: asset.size,
    downloadUrl: asset.browser_download_url,
    downloadCount: asset.download_count ?? 0,
    detectedAbi,
    compatibility,
    score,
    isPrerelease,
    releaseTag: release.tag_name,
    publishedAt,
    sha256: extractSha256(asset.digest),
  };
}

export interface ReleaseInspectionResult {
  apkStatus: ApkStatus;
  statusMessage: string;
  recommendedApk: ApkAsset | null;
  latestRelease: ReleaseSummary | null;
  releases: ReleaseSummary[];
}

export function inspectReleases(
  rawReleases: readonly RawGitHubRelease[],
  deviceAbis: readonly string[],
  includePrerelease: boolean
): ReleaseInspectionResult {
  const normalizedAbis =
    deviceAbis.length > 0 ? deviceAbis.map(normalizeAbiToken) : [...DEFAULT_DEVICE_ABIS];
  const nonDraftReleases = rawReleases.filter((r) => !r.draft);
  const hasHiddenPrereleases =
    !includePrerelease && nonDraftReleases.some((r) => Boolean(r.prerelease));

  const eligible = nonDraftReleases
    .filter((r) => includePrerelease || !r.prerelease)
    .slice()
    .sort((a, b) => {
      const timeA = Date.parse(a.published_at ?? a.created_at ?? "") || 0;
      const timeB = Date.parse(b.published_at ?? b.created_at ?? "") || 0;
      return timeB - timeA;
    });

  if (eligible.length === 0) {
    return {
      apkStatus: APK_STATUS.NO_RELEASES,
      statusMessage: hasHiddenPrereleases
        ? "该仓库暂无正式 Release，但存在预发布版本（可在设置中开启「包含预发布版本」后重试）。"
        : "该仓库暂未发布任何 Release。",
      recommendedApk: null,
      latestRelease: null,
      releases: [],
    };
  }

  let totalApkCount = 0;
  const allApks: ApkAsset[] = [];

  const releases: ReleaseSummary[] = eligible.map((release, index) => {
    const publishedAt = release.published_at ?? release.created_at ?? new Date(0).toISOString();
    const rawAssets = release.assets ?? [];
    const apkAssets = rawAssets
      .filter((asset) => isApkAssetName(asset.name))
      .map((asset) => toApkAsset(asset, release, publishedAt, index, normalizedAbis))
      .sort((a, b) => b.score - a.score || b.downloadCount - a.downloadCount);

    totalApkCount += apkAssets.length;
    for (const apk of apkAssets) {
      allApks.push(apk);
    }

    return {
      id: release.id,
      tagName: release.tag_name,
      name: (release.name && release.name.trim()) ? release.name.trim() : release.tag_name,
      body: release.body ?? "",
      publishedAt,
      prerelease: Boolean(release.prerelease),
      htmlUrl: release.html_url ?? "",
      apkAssets,
      totalAssetCount: rawAssets.length,
    };
  });

  const latestRelease = releases[0] ?? null;

  if (totalApkCount === 0) {
    return {
      apkStatus: APK_STATUS.NO_APK_ASSETS,
      statusMessage: `已检查 ${releases.length} 个 Release，但均未包含 .apk 安装包（仅包含源码或其他平台文件）。`,
      recommendedApk: null,
      latestRelease,
      releases,
    };
  }

  const compatibleApks = allApks
    .filter((apk) => apk.compatibility !== APK_COMPATIBILITY.INCOMPATIBLE)
    .sort((a, b) => b.score - a.score || b.downloadCount - a.downloadCount);

  if (compatibleApks.length === 0) {
    const detectedSet = Array.from(new Set(allApks.map((apk) => apk.detectedAbi)));
    return {
      apkStatus: APK_STATUS.NO_COMPATIBLE_ABI,
      statusMessage: `发现 ${totalApkCount} 个 APK（架构：${detectedSet.join(" / ")}），但均不适配当前设备架构（${normalizedAbis.join(", ")}）。`,
      recommendedApk: null,
      latestRelease,
      releases,
    };
  }

  const recommendedApk = compatibleApks[0] ?? null;
  let statusMessage = "已找到适配当前设备的 APK 安装包。";
  if (recommendedApk) {
    if (recommendedApk.compatibility === APK_COMPATIBILITY.EXACT_MATCH) {
      statusMessage = `已找到精准适配当前设备（${recommendedApk.detectedAbi}）的 APK 安装包。`;
    } else if (recommendedApk.compatibility === APK_COMPATIBILITY.UNIVERSAL) {
      statusMessage =
        recommendedApk.detectedAbi === DETECTED_ABI.UNKNOWN
          ? "已找到未标注架构的 APK 安装包，默认按通用包处理。"
          : "已找到通用架构（universal）APK 安装包，可适配当前设备。";
    } else if (recommendedApk.compatibility === APK_COMPATIBILITY.FALLBACK_COMPATIBLE) {
      statusMessage = `未找到首选架构包，已选择向下兼容的 ${recommendedApk.detectedAbi} 安装包。`;
    }
  }

  return {
    apkStatus: APK_STATUS.COMPATIBLE_FOUND,
    statusMessage,
    recommendedApk,
    latestRelease,
    releases,
  };
}
