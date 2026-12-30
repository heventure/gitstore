import { CACHE_TTL } from "./cache.ts";
import type { HybridCache } from "./cache.ts";
import {
  CURATED_APPS,
  getCategoryItems,
  getCuratedByAuthor,
  getCuratedByFullName,
  searchCurated,
  stripCuratedSeed,
} from "./curated.ts";
import { GitHubApiError } from "./github.ts";
import type { GitHubClient } from "./github.ts";
import {
  classifySearchInput,
  inspectReleases,
  isValidGitHubOwner,
  isValidGitHubRepo,
} from "./parser.ts";
import {
  RANKING_SOURCE,
  RANKING_TYPE,
} from "./types.ts";
import type {
  AppSummary,
  CacheStatus,
  DiscoverResponse,
  ExecutionContextLike,
  RankedAppSummary,
  RankingSource,
  RankingType,
  RankingsResponse,
  RawGitHubRepo,
  RepoDetail,
  RepoInspectResponse,
  SearchMode,
  SearchResponse,
} from "./types.ts";

export interface ServiceResult<T> {
  data: T;
  cacheStatus: CacheStatus;
}

const DAY_MS = 86_400_000;

function formatDisplayName(name: string): string {
  return name
    .replace(/[-_]+/g, " ")
    .replace(/\b[a-z]/g, (ch) => ch.toUpperCase());
}

export function inferCategory(repo: RawGitHubRepo): string {
  const hay = `${repo.name} ${repo.description ?? ""} ${(repo.topics ?? []).join(" ")}`.toLowerCase();
  if (/(manga|comic|rss|ebook|epub|reader|book|feed)/.test(hay)) return "reading";
  if (/(music|audio|video|player|podcast|youtube|stream|media|mpv|dl)/.test(hay)) return "media";
  if (/(password|keepass|2fa|totp|otp|vault|privacy|encrypt|security|authenticator|vpn)/.test(hay)) {
    return "privacy";
  }
  if (/(chat|messenger|matrix|mastodon|mail|email|social|client|fediverse|signal)/.test(hay)) {
    return "clients";
  }
  if (/(terminal|shell|adb|shizuku|root|debug|dev|git|sdk|compiler|analyzer|editor)/.test(hay)) {
    return "dev";
  }
  return "tools";
}

export function calculateRisingScore(
  stars: number,
  createdAt: string,
  updatedAt: string,
  nowMs: number
): number {
  const createdMs = Date.parse(createdAt);
  const updatedMs = Date.parse(updatedAt);
  const ageDays = Number.isFinite(createdMs) ? Math.max(1, (nowMs - createdMs) / DAY_MS) : 365;
  const starVelocity = Math.max(0, stars) / ageDays;
  const daysSinceUpdate = Number.isFinite(updatedMs)
    ? Math.max(0, (nowMs - updatedMs) / DAY_MS)
    : 365;
  const recencyBoost =
    daysSinceUpdate <= 7 ? 30 : daysSinceUpdate <= 30 ? 15 : daysSinceUpdate <= 90 ? 5 : 0;
  return Math.round((starVelocity * 10 + recencyBoost) * 10) / 10;
}

export function mapRawRepoToAppSummary(
  repo: RawGitHubRepo,
  nowMs: number,
  overrides: { hasApk?: boolean; latestVersion?: string | null } = {}
): AppSummary {
  const curated = getCuratedByFullName(repo.full_name);
  const owner = repo.owner.login;
  const name = repo.name;
  const updatedAt = repo.pushed_at ?? repo.updated_at ?? new Date(nowMs).toISOString();
  const createdAt = repo.created_at ?? updatedAt;
  const stars = repo.stargazers_count ?? 0;
  const topics = repo.topics ?? [];
  const looksLikeApk =
    overrides.hasApk ??
    curated?.hasApk ??
    topics.some((t) => /^(apk|android-app|fdroid|f-droid)$/.test(t.toLowerCase()));

  return {
    owner,
    name,
    fullName: repo.full_name,
    displayName: curated?.displayName ?? formatDisplayName(name),
    description: repo.description?.trim() || curated?.description || "",
    category: curated?.category ?? inferCategory(repo),
    stars,
    forks: repo.forks_count ?? 0,
    language: repo.language ?? curated?.language ?? null,
    avatarUrl: repo.owner.avatar_url ?? curated?.avatarUrl ?? null,
    htmlUrl: repo.html_url ?? `https://github.com/${owner}/${name}`,
    latestVersion: overrides.latestVersion ?? curated?.latestVersion ?? null,
    hasApk: looksLikeApk,
    updatedAt,
    risingScore: calculateRisingScore(stars, createdAt, updatedAt, nowMs),
  };
}

export function mapRawRepoToRepoDetail(repo: RawGitHubRepo, nowMs: number): RepoDetail {
  const fallbackIso = new Date(nowMs).toISOString();
  const spdx = repo.license?.spdx_id;
  const license =
    spdx && spdx !== "NOASSERTION" ? spdx : (repo.license?.name ?? null);
  return {
    owner: repo.owner.login,
    name: repo.name,
    fullName: repo.full_name,
    description: repo.description?.trim() ?? "",
    stars: repo.stargazers_count ?? 0,
    forks: repo.forks_count ?? 0,
    language: repo.language ?? null,
    license,
    topics: repo.topics ?? [],
    avatarUrl: repo.owner.avatar_url ?? null,
    htmlUrl: repo.html_url ?? `https://github.com/${repo.owner.login}/${repo.name}`,
    updatedAt: repo.pushed_at ?? repo.updated_at ?? fallbackIso,
    createdAt: repo.created_at ?? fallbackIso,
    openIssues: repo.open_issues_count ?? 0,
  };
}

function formatRecentBadge(updatedAt: string, nowMs: number): string {
  const updatedMs = Date.parse(updatedAt);
  if (!Number.isFinite(updatedMs)) {
    return "近期更新";
  }
  const diffDays = Math.floor(Math.max(0, nowMs - updatedMs) / DAY_MS);
  if (diffDays <= 0) return "今日更新";
  if (diffDays === 1) return "昨天更新";
  if (diffDays <= 30) return `${diffDays}天前更新`;
  return "近期更新";
}

function buildRankedSlice(
  apps: readonly AppSummary[],
  type: RankingType,
  category: string,
  page: number,
  perPage: number,
  nowMs: number
): { items: RankedAppSummary[]; hasMore: boolean } {
  const normalizedCat = category.trim().toLowerCase();
  const filtered = normalizedCat
    ? apps.filter((app) => app.category.toLowerCase() === normalizedCat)
    : [...apps];

  filtered.sort((a, b) => {
    if (type === RANKING_TYPE.RISING) {
      return b.risingScore - a.risingScore || b.stars - a.stars;
    }
    if (type === RANKING_TYPE.RECENT) {
      const timeA = Date.parse(a.updatedAt) || 0;
      const timeB = Date.parse(b.updatedAt) || 0;
      return timeB - timeA || b.stars - a.stars;
    }
    return b.stars - a.stars || b.risingScore - a.risingScore;
  });

  const start = (page - 1) * perPage;
  const pageSlice = filtered.slice(start, start + perPage);
  const items: RankedAppSummary[] = pageSlice.map((app, index) => {
    const rank = start + index + 1;
    let badgeText: string | null = null;
    if (type === RANKING_TYPE.TOP_STARS) {
      badgeText = rank <= 3 ? `热门 #${rank}` : null;
    } else if (type === RANKING_TYPE.RISING) {
      badgeText = `飙升 ${Math.round(app.risingScore)}`;
    } else {
      badgeText = formatRecentBadge(app.updatedAt, nowMs);
    }
    return {
      ...app,
      rank,
      badgeText,
    };
  });

  return {
    items,
    hasMore: start + perPage < filtered.length,
  };
}

function mergeApps(primary: readonly AppSummary[], secondary: readonly AppSummary[]): AppSummary[] {
  const seen = new Set<string>();
  const result: AppSummary[] = [];
  for (const app of [...primary, ...secondary]) {
    const key = app.fullName.toLowerCase();
    if (!seen.has(key)) {
      seen.add(key);
      result.push(app);
    }
  }
  return result;
}

function scheduleCacheWrite(
  ctx: ExecutionContextLike | undefined,
  promise: Promise<void>
): Promise<void> | undefined {
  if (ctx) {
    ctx.waitUntil(promise);
    return undefined;
  }
  return promise;
}

export interface DiscoveryServiceDeps {
  cache: HybridCache;
  github: GitHubClient;
  now?: () => number;
}

export class DiscoveryService {
  private readonly cache: HybridCache;
  private readonly github: GitHubClient;
  private readonly now: () => number;

  constructor(deps: DiscoveryServiceDeps) {
    this.cache = deps.cache;
    this.github = deps.github;
    this.now = deps.now ?? (() => Date.now());
  }

  async getDiscover(ctx?: ExecutionContextLike): Promise<ServiceResult<DiscoverResponse>> {
    const cacheKey = "discover:v1";
    const cached = await this.cache.get<DiscoverResponse>(cacheKey);
    if (cached) {
      return { data: cached.value, cacheStatus: cached.status };
    }

    const nowIso = new Date(this.now()).toISOString();
    const featured = CURATED_APPS.filter((app) => app.featured).map(stripCuratedSeed);
    const risingPreview = [...CURATED_APPS]
      .sort((a, b) => b.risingScore - a.risingScore)
      .slice(0, 8)
      .map(stripCuratedSeed);

    const payload: DiscoverResponse = {
      featured,
      risingPreview,
      categories: getCategoryItems(),
      updatedAt: nowIso,
    };

    const writePromise = scheduleCacheWrite(
      ctx,
      this.cache.set(cacheKey, payload, CACHE_TTL.DISCOVER_SECONDS, CACHE_TTL.DISCOVER_STALE_SECONDS)
    );
    if (writePromise) {
      await writePromise;
    }

    return { data: payload, cacheStatus: "MISS" };
  }

  async getRankings(
    type: RankingType,
    category: string,
    page: number,
    perPage: number,
    ctx?: ExecutionContextLike
  ): Promise<ServiceResult<RankingsResponse>> {
    const nowMs = this.now();
    const normalizedCategory = category.trim().toLowerCase();
    const cacheKey = `rankings:v1:${type}:${normalizedCategory}:${page}:${perPage}`;

    const cached = await this.cache.get<RankingsResponse>(cacheKey);
    if (cached) {
      return {
        data: {
          ...cached.value,
          source: RANKING_SOURCE.CACHE,
        },
        cacheStatus: cached.status,
      };
    }

    let source: RankingSource = RANKING_SOURCE.CURATED_FALLBACK;
    let pool: AppSummary[] = CURATED_APPS.map(stripCuratedSeed);

    try {
      const liveRepos = await this.fetchLiveRankingRepos(type, normalizedCategory, page, perPage, nowMs);
      if (liveRepos.length > 0) {
        const mapped = liveRepos.map((repo) => mapRawRepoToAppSummary(repo, nowMs));
        pool = mergeApps(mapped, pool);
        source = RANKING_SOURCE.LIVE;
      }
    } catch {
      const stale = await this.cache.get<RankingsResponse>(cacheKey, true);
      if (stale) {
        return {
          data: {
            ...stale.value,
            source: RANKING_SOURCE.CACHE,
          },
          cacheStatus: "STALE",
        };
      }
      source = RANKING_SOURCE.CURATED_FALLBACK;
    }

    const { items, hasMore } = buildRankedSlice(pool, type, normalizedCategory, page, perPage, nowMs);
    const response: RankingsResponse = {
      type,
      items,
      page,
      hasMore,
      cachedAt: new Date(nowMs).toISOString(),
      source,
    };

    const ttl = source === RANKING_SOURCE.LIVE ? CACHE_TTL.RANKINGS_SECONDS : 120;
    const writePromise = scheduleCacheWrite(
      ctx,
      this.cache.set(cacheKey, response, ttl, CACHE_TTL.RANKINGS_STALE_SECONDS)
    );
    if (writePromise) {
      await writePromise;
    }

    return {
      data: response,
      cacheStatus: "MISS",
    };
  }

  private async fetchLiveRankingRepos(
    type: RankingType,
    category: string,
    page: number,
    perPage: number,
    nowMs: number
  ): Promise<RawGitHubRepo[]> {
    const categoryTerm = category ? ` ${category}` : "";
    if (type === RANKING_TYPE.RISING) {
      const createdAfter = new Date(nowMs - 180 * DAY_MS).toISOString().slice(0, 10);
      const result = await this.github.searchRepos(
        `topic:android apk${categoryTerm} created:>${createdAfter} archived:false`,
        { sort: "stars", order: "desc", page, perPage }
      );
      return result.items;
    }
    if (type === RANKING_TYPE.RECENT) {
      const result = await this.github.searchRepos(
        `topic:android apk${categoryTerm} stars:>50 archived:false`,
        { sort: "updated", order: "desc", page, perPage }
      );
      return result.items;
    }
    const result = await this.github.searchRepos(
      `topic:android apk${categoryTerm} archived:false`,
      { sort: "stars", order: "desc", page, perPage }
    );
    return result.items;
  }

  async search(
    rawQuery: string,
    mode: SearchMode,
    page: number,
    ctx?: ExecutionContextLike
  ): Promise<ServiceResult<SearchResponse>> {
    const parsed = classifySearchInput(rawQuery, mode);
    const nowMs = this.now();

    if (parsed.kind === "direct_repo") {
      const cacheKey = `search:direct:${parsed.owner.toLowerCase()}/${parsed.repo.toLowerCase()}`;
      const cached = await this.cache.get<SearchResponse>(cacheKey);
      if (cached) {
        return { data: cached.value, cacheStatus: cached.status };
      }

      const items: AppSummary[] = [];
      const curated = getCuratedByFullName(`${parsed.owner}/${parsed.repo}`);
      try {
        const repo = await this.github.getRepo(parsed.owner, parsed.repo);
        items.push(mapRawRepoToAppSummary(repo, nowMs));
      } catch {
        if (curated) {
          items.push(stripCuratedSeed(curated));
        } else {
          items.push({
            owner: parsed.owner,
            name: parsed.repo,
            fullName: `${parsed.owner}/${parsed.repo}`,
            displayName: formatDisplayName(parsed.repo),
            description: "点击直达该仓库检查 Release 与兼容 APK。",
            category: "tools",
            stars: 0,
            forks: 0,
            language: null,
            avatarUrl: null,
            htmlUrl: `https://github.com/${parsed.owner}/${parsed.repo}`,
            latestVersion: parsed.releaseTag ?? null,
            hasApk: false,
            updatedAt: new Date(nowMs).toISOString(),
            risingScore: 0,
          });
        }
      }

      const response: SearchResponse = {
        kind: "direct_repo",
        owner: parsed.owner,
        repo: parsed.repo,
        items,
      };
      const writePromise = scheduleCacheWrite(
        ctx,
        this.cache.set(cacheKey, response, CACHE_TTL.SEARCH_SECONDS, CACHE_TTL.SEARCH_STALE_SECONDS)
      );
      if (writePromise) {
        await writePromise;
      }
      return { data: response, cacheStatus: "MISS" };
    }

    if (parsed.kind === "author") {
      const cacheKey = `search:author:${parsed.owner.toLowerCase()}`;
      const cached = await this.cache.get<SearchResponse>(cacheKey);
      if (cached) {
        return { data: cached.value, cacheStatus: cached.status };
      }

      let items: AppSummary[];
      try {
        const repos = await this.github.getUserRepos(parsed.owner, 30);
        const originals = repos.filter((r) => !r.archived && !r.fork);
        const sourceRepos = originals.length > 0 ? originals : repos;
        items = sourceRepos
          .map((repo) => mapRawRepoToAppSummary(repo, nowMs))
          .sort((a, b) => b.stars - a.stars);
      } catch {
        const stale = await this.cache.get<SearchResponse>(cacheKey, true);
        if (stale) {
          return { data: stale.value, cacheStatus: "STALE" };
        }
        items = getCuratedByAuthor(parsed.owner);
      }

      const response: SearchResponse = {
        kind: "author",
        owner: parsed.owner,
        items,
      };
      const writePromise = scheduleCacheWrite(
        ctx,
        this.cache.set(cacheKey, response, CACHE_TTL.SEARCH_SECONDS, CACHE_TTL.SEARCH_STALE_SECONDS)
      );
      if (writePromise) {
        await writePromise;
      }
      return { data: response, cacheStatus: "MISS" };
    }

    const query = parsed.query;
    const cacheKey = `search:kw:${query.toLowerCase()}:${page}`;
    const cached = await this.cache.get<SearchResponse>(cacheKey);
    if (cached) {
      return { data: cached.value, cacheStatus: cached.status };
    }

    let items: AppSummary[];
    let totalCount: number;
    try {
      const searchResult = await this.github.searchRepos(`${query} android`, {
        sort: "best-match",
        page,
        perPage: 20,
      });
      items = searchResult.items.map((repo) => mapRawRepoToAppSummary(repo, nowMs));
      totalCount = searchResult.total_count;
      if (page === 1) {
        const curatedMatches = searchCurated(query);
        if (curatedMatches.length > 0) {
          items = mergeApps(items, curatedMatches);
          totalCount = Math.max(totalCount, items.length);
        }
      }
    } catch {
      const stale = await this.cache.get<SearchResponse>(cacheKey, true);
      if (stale) {
        return { data: stale.value, cacheStatus: "STALE" };
      }
      const curatedMatches = page === 1 ? searchCurated(query) : [];
      items = curatedMatches;
      totalCount = curatedMatches.length;
    }

    const response: SearchResponse = {
      kind: "search",
      query,
      items,
      totalCount,
      page,
    };
    const writePromise = scheduleCacheWrite(
      ctx,
      this.cache.set(cacheKey, response, CACHE_TTL.SEARCH_SECONDS, CACHE_TTL.SEARCH_STALE_SECONDS)
    );
    if (writePromise) {
      await writePromise;
    }
    return { data: response, cacheStatus: "MISS" };
  }

  async inspectRepo(
    rawOwner: string,
    rawRepo: string,
    deviceAbis: readonly string[],
    includePrerelease: boolean,
    ctx?: ExecutionContextLike
  ): Promise<ServiceResult<RepoInspectResponse>> {
    const owner = rawOwner.trim();
    const repo = rawRepo.trim().endsWith(".git") ? rawRepo.trim().slice(0, -4) : rawRepo.trim();

    if (!isValidGitHubOwner(owner) || !isValidGitHubRepo(repo)) {
      throw new GitHubApiError("无效的 GitHub 仓库路径（owner/repo）。", 400, false);
    }

    const cacheKey = `inspect:v1:${owner.toLowerCase()}/${repo.toLowerCase()}:${deviceAbis.join(",")}:${includePrerelease}`;
    const cached = await this.cache.get<RepoInspectResponse>(cacheKey);
    if (cached) {
      return { data: cached.value, cacheStatus: cached.status };
    }

    try {
      const [rawRepoData, rawReleases] = await Promise.all([
        this.github.getRepo(owner, repo),
        this.github.getRepoReleases(owner, repo, 15),
      ]);

      const nowMs = this.now();
      const repoDetail = mapRawRepoToRepoDetail(rawRepoData, nowMs);
      const inspection = inspectReleases(rawReleases, deviceAbis, includePrerelease);

      const response: RepoInspectResponse = {
        repo: repoDetail,
        apkStatus: inspection.apkStatus,
        statusMessage: inspection.statusMessage,
        recommendedApk: inspection.recommendedApk,
        latestRelease: inspection.latestRelease,
        releases: inspection.releases,
        cachedAt: new Date(nowMs).toISOString(),
      };

      const writePromise = scheduleCacheWrite(
        ctx,
        this.cache.set(cacheKey, response, CACHE_TTL.INSPECT_SECONDS, CACHE_TTL.INSPECT_STALE_SECONDS)
      );
      if (writePromise) {
        await writePromise;
      }

      return { data: response, cacheStatus: "MISS" };
    } catch (error) {
      if (error instanceof GitHubApiError && error.status === 404) {
        throw error;
      }
      const stale = await this.cache.get<RepoInspectResponse>(cacheKey, true);
      if (stale) {
        return { data: stale.value, cacheStatus: "STALE" };
      }
      throw error;
    }
  }
}
