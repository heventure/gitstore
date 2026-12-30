import type {
  RawGitHubRelease,
  RawGitHubRepo,
} from "./types.ts";

export class GitHubApiError extends Error {
  readonly status: number;
  readonly isRateLimit: boolean;
  readonly resetAt: string | null;

  constructor(message: string, status: number, isRateLimit = false, resetAt: string | null = null) {
    super(message);
    this.name = "GitHubApiError";
    this.status = status;
    this.isRateLimit = isRateLimit;
    this.resetAt = resetAt;
  }
}

export interface GitHubSearchResponse<T> {
  total_count: number;
  incomplete_results?: boolean;
  items: T[];
}

export type FetchLike = (
  input: string | URL | Request,
  init?: RequestInit
) => Promise<Response>;

export interface GitHubClientOptions {
  token?: string;
  fetchFn?: FetchLike;
  baseUrl?: string;
  userAgent?: string;
  timeoutMs?: number;
}

interface EtagEntry {
  etag: string;
  data: unknown;
}

const DEFAULT_BASE_URL = "https://api.github.com";
const DEFAULT_USER_AGENT = "GitStore-API/1.0";
const DEFAULT_TIMEOUT_MS = 10_000;
const MAX_ETAG_ENTRIES = 128;

export class GitHubClient {
  private readonly token: string | undefined;
  private readonly fetchFn: FetchLike;
  private readonly baseUrl: string;
  private readonly userAgent: string;
  private readonly timeoutMs: number;
  private readonly etagCache: Map<string, EtagEntry>;

  constructor(options: GitHubClientOptions = {}) {
    const trimmedToken = options.token?.trim();
    this.token = trimmedToken ? trimmedToken : undefined;
    this.fetchFn = options.fetchFn ?? ((input, init) => fetch(input, init));
    this.baseUrl = (options.baseUrl ?? DEFAULT_BASE_URL).replace(/\/+$/, "");
    this.userAgent = options.userAgent ?? DEFAULT_USER_AGENT;
    this.timeoutMs = options.timeoutMs ?? DEFAULT_TIMEOUT_MS;
    this.etagCache = new Map();
  }

  get hasToken(): boolean {
    return this.token !== undefined;
  }

  private async requestJson<T>(path: string): Promise<T> {
    const url = `${this.baseUrl}${path}`;
    const headers = new Headers({
      Accept: "application/vnd.github+json",
      "User-Agent": this.userAgent,
      "X-GitHub-Api-Version": "2022-11-28",
    });

    if (this.token) {
      headers.set("Authorization", `Bearer ${this.token}`);
    }

    const cachedEtag = this.etagCache.get(url);
    if (cachedEtag) {
      headers.set("If-None-Match", cachedEtag.etag);
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), this.timeoutMs);

    let response: Response;
    try {
      response = await this.fetchFn(url, {
        method: "GET",
        headers,
        signal: controller.signal,
      });
    } catch (error) {
      const detail = error instanceof Error ? error.message : String(error);
      throw new GitHubApiError(`无法连接 GitHub API: ${detail}`, 502, false);
    } finally {
      clearTimeout(timer);
    }

    if (response.status === 304 && cachedEtag) {
      return cachedEtag.data as T;
    }

    const remaining = response.headers.get("x-ratelimit-remaining");
    const resetHeader = response.headers.get("x-ratelimit-reset");
    const resetAt =
      resetHeader && /^\d+$/.test(resetHeader)
        ? new Date(Number(resetHeader) * 1000).toISOString()
        : null;

    if (response.status === 429 || (response.status === 403 && remaining === "0")) {
      throw new GitHubApiError(
        this.hasToken
          ? "已触发 GitHub API 速率限制，请稍后重试。"
          : "已触发 GitHub 未认证速率限制（60 次/小时），请在后端或客户端配置 GITHUB_TOKEN。",
        response.status,
        true,
        resetAt
      );
    }

    if (response.status === 403) {
      const bodyText = await response.text().catch(() => "");
      if (/rate limit/i.test(bodyText)) {
        throw new GitHubApiError(
          "已触发 GitHub API 速率限制，请稍后重试或配置 GITHUB_TOKEN。",
          403,
          true,
          resetAt
        );
      }
      throw new GitHubApiError("GitHub API 拒绝访问（403）。", 403, false, resetAt);
    }

    if (response.status === 404) {
      throw new GitHubApiError("未在 GitHub 找到对应仓库或用户。", 404, false);
    }

    if (!response.ok) {
      throw new GitHubApiError(`GitHub API 返回异常状态码 ${response.status}。`, response.status, false);
    }

    const data = (await response.json()) as T;
    const etag = response.headers.get("etag");
    if (etag) {
      this.storeEtag(url, etag, data);
    }
    return data;
  }

  private storeEtag(url: string, etag: string, data: unknown): void {
    if (this.etagCache.has(url)) {
      this.etagCache.delete(url);
    } else if (this.etagCache.size >= MAX_ETAG_ENTRIES) {
      const oldest = this.etagCache.keys().next().value;
      if (oldest !== undefined) {
        this.etagCache.delete(oldest);
      }
    }
    this.etagCache.set(url, { etag, data });
  }

  async getRepo(owner: string, repo: string): Promise<RawGitHubRepo> {
    const safeOwner = encodeURIComponent(owner);
    const safeRepo = encodeURIComponent(repo);
    return this.requestJson<RawGitHubRepo>(`/repos/${safeOwner}/${safeRepo}`);
  }

  async getRepoReleases(owner: string, repo: string, perPage = 15): Promise<RawGitHubRelease[]> {
    const safeOwner = encodeURIComponent(owner);
    const safeRepo = encodeURIComponent(repo);
    const clamped = Math.max(1, Math.min(30, Math.floor(perPage)));
    return this.requestJson<RawGitHubRelease[]>(
      `/repos/${safeOwner}/${safeRepo}/releases?per_page=${clamped}`
    );
  }

  async getUserRepos(owner: string, perPage = 30): Promise<RawGitHubRepo[]> {
    const safeOwner = encodeURIComponent(owner);
    const clamped = Math.max(1, Math.min(50, Math.floor(perPage)));
    return this.requestJson<RawGitHubRepo[]>(
      `/users/${safeOwner}/repos?sort=updated&per_page=${clamped}`
    );
  }

  async searchRepos(
    query: string,
    options: { sort?: "stars" | "updated" | "best-match"; order?: "desc" | "asc"; page?: number; perPage?: number } = {}
  ): Promise<GitHubSearchResponse<RawGitHubRepo>> {
    const params = new URLSearchParams({
      q: query,
      page: String(Math.max(1, Math.floor(options.page ?? 1))),
      per_page: String(Math.max(1, Math.min(50, Math.floor(options.perPage ?? 20)))),
    });
    if (options.sort && options.sort !== "best-match") {
      params.set("sort", options.sort);
      params.set("order", options.order ?? "desc");
    }
    return this.requestJson<GitHubSearchResponse<RawGitHubRepo>>(
      `/search/repositories?${params.toString()}`
    );
  }
}
