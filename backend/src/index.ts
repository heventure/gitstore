import { HybridCache } from "./cache.ts";
import { DiscoveryService } from "./discovery.ts";
import { GitHubApiError, GitHubClient } from "./github.ts";
import type { FetchLike } from "./github.ts";
import { parseAbiList } from "./parser.ts";
import { RANKING_TYPE, SEARCH_MODE } from "./types.ts";
import type {
  CacheStatus,
  ErrorResponse,
  ExecutionContextLike,
  GitStoreEnv,
  HealthResponse,
  RankingType,
  SearchMode,
} from "./types.ts";

export interface AppDeps {
  githubToken?: string;
  fetchFn?: FetchLike;
  cache?: HybridCache;
  now?: () => number;
  log?: (entry: Record<string, unknown>) => void;
}

export interface GitStoreApp {
  fetch(request: Request, ctx?: ExecutionContextLike): Promise<Response>;
}

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

const VALID_RANKING_TYPES = new Set<string>(Object.values(RANKING_TYPE));
const VALID_SEARCH_MODES = new Set<string>(Object.values(SEARCH_MODE));

function jsonResponse(
  body: unknown,
  status = 200,
  extraHeaders: Record<string, string> = {}
): Response {
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    ...CORS_HEADERS,
    ...extraHeaders,
  });
  return new Response(JSON.stringify(body), { status, headers });
}

function errorResponse(
  error: string,
  message: string,
  status: number,
  cacheStatus: CacheStatus = "BYPASS"
): Response {
  const payload: ErrorResponse = { error, message };
  return jsonResponse(payload, status, { "X-Cache": cacheStatus });
}

function parsePositiveInt(value: string | null, fallback: number, max: number): number {
  if (!value) return fallback;
  const parsed = Number.parseInt(value, 10);
  if (!Number.isFinite(parsed) || parsed < 1) return fallback;
  return Math.min(parsed, max);
}

function parseBoolean(value: string | null, fallback = false): boolean {
  if (!value) return fallback;
  const lower = value.trim().toLowerCase();
  return lower === "true" || lower === "1" || lower === "yes";
}

function safeDecode(segment: string): string {
  try {
    return decodeURIComponent(segment);
  } catch {
    return segment;
  }
}

export function createApp(deps: AppDeps = {}): GitStoreApp {
  const now = deps.now ?? (() => Date.now());
  const cache = deps.cache ?? new HybridCache({ now });
  const github = new GitHubClient({
    token: deps.githubToken,
    fetchFn: deps.fetchFn,
  });
  const discovery = new DiscoveryService({ cache, github, now });
  const emitLog =
    deps.log ??
    ((entry: Record<string, unknown>) => {
      console.log(JSON.stringify(entry));
    });

  return {
    async fetch(request: Request, ctx?: ExecutionContextLike): Promise<Response> {
      const startedAt = now();
      const url = new URL(request.url);
      const path = url.pathname.replace(/\/+$/, "") || "/";
      let cacheStatus: CacheStatus = "BYPASS";
      let response: Response;

      try {
        if (request.method === "OPTIONS") {
          response = new Response(null, { status: 204, headers: CORS_HEADERS });
        } else if (request.method !== "GET") {
          response = errorResponse("METHOD_NOT_ALLOWED", "仅支持 GET 与 OPTIONS 请求。", 405);
        } else if (path === "/api/health") {
          const payload: HealthResponse = {
            status: "ok",
            service: "gitstore-api",
            rateLimitConfigured: github.hasToken,
            timestamp: new Date(now()).toISOString(),
          };
          response = jsonResponse(payload, 200, { "X-Cache": "BYPASS" });
        } else if (path === "/api/discover") {
          const result = await discovery.getDiscover(ctx);
          cacheStatus = result.cacheStatus;
          response = jsonResponse(result.data, 200, { "X-Cache": cacheStatus });
        } else if (path === "/api/rankings") {
          const rawType = url.searchParams.get("type")?.trim() || RANKING_TYPE.TOP_STARS;
          if (!VALID_RANKING_TYPES.has(rawType)) {
            response = errorResponse(
              "INVALID_RANKING_TYPE",
              `不支持的榜单类型：${rawType}，可选值为 top_stars、rising、recent。`,
              400
            );
          } else {
            const category = url.searchParams.get("category") ?? "";
            const page = parsePositiveInt(url.searchParams.get("page"), 1, 50);
            const perPage = parsePositiveInt(url.searchParams.get("per_page"), 20, 50);
            const result = await discovery.getRankings(
              rawType as RankingType,
              category,
              page,
              perPage,
              ctx
            );
            cacheStatus = result.cacheStatus;
            response = jsonResponse(result.data, 200, {
              "X-Cache": cacheStatus,
              "X-GitStore-Source": result.data.source,
            });
          }
        } else if (path === "/api/search") {
          const q = url.searchParams.get("q")?.trim() ?? "";
          if (!q) {
            response = errorResponse(
              "MISSING_QUERY",
              "请提供搜索关键词、GitHub 链接、owner/repo 或 @author。",
              400
            );
          } else {
            const rawMode = url.searchParams.get("mode")?.trim().toLowerCase() || SEARCH_MODE.AUTO;
            if (!VALID_SEARCH_MODES.has(rawMode)) {
              response = errorResponse(
                "INVALID_SEARCH_MODE",
                `不支持的搜索模式：${rawMode}，可选值为 auto、repo、author。`,
                400
              );
            } else {
              const page = parsePositiveInt(url.searchParams.get("page"), 1, 50);
              const result = await discovery.search(q, rawMode as SearchMode, page, ctx);
              cacheStatus = result.cacheStatus;
              response = jsonResponse(result.data, 200, { "X-Cache": cacheStatus });
            }
          }
        } else {
          const inspectMatch = /^\/api\/repos\/([^/]+)\/([^/]+)\/inspect$/.exec(path);
          if (inspectMatch) {
            const owner = safeDecode(inspectMatch[1] ?? "");
            const repo = safeDecode(inspectMatch[2] ?? "");
            const abis = parseAbiList(url.searchParams.get("abi"));
            const includePrerelease = parseBoolean(
              url.searchParams.get("include_prerelease"),
              false
            );
            const result = await discovery.inspectRepo(
              owner,
              repo,
              abis,
              includePrerelease,
              ctx
            );
            cacheStatus = result.cacheStatus;
            response = jsonResponse(result.data, 200, { "X-Cache": cacheStatus });
          } else {
            response = errorResponse("NOT_FOUND", `未找到接口：${path}`, 404);
          }
        }
      } catch (error) {
        if (error instanceof GitHubApiError) {
          const status = error.isRateLimit
            ? 429
            : error.status === 400 || error.status === 404
              ? error.status
              : 502;
          const code = error.isRateLimit
            ? "RATE_LIMITED"
            : error.status === 400
              ? "INVALID_PARAMETER"
              : error.status === 404
                ? "REPO_NOT_FOUND"
                : "UPSTREAM_ERROR";
          response = errorResponse(code, error.message, status, cacheStatus);
        } else {
          const message = error instanceof Error ? error.message : "Unknown error";
          console.error(
            JSON.stringify({
              message: "unhandled error",
              method: request.method,
              path,
              error: message,
            })
          );
          response = errorResponse("INTERNAL_ERROR", "服务器内部错误，请稍后重试。", 500, cacheStatus);
        }
      }

      emitLog({
        message: "request completed",
        method: request.method,
        path,
        status: response.status,
        cache: cacheStatus,
        latencyMs: Math.max(0, now() - startedAt),
      });

      return response;
    },
  };
}

// Keep a bounded isolate-level memory cache fallback when KV is unbound.
const defaultMemoryCache = new HybridCache();

const worker = {
  async fetch(
    request: Request,
    env: GitStoreEnv,
    ctx: ExecutionContextLike
  ): Promise<Response> {
    const cache = env.CACHE_KV ? new HybridCache({ kv: env.CACHE_KV }) : defaultMemoryCache;
    const app = createApp({
      githubToken: env.GITHUB_TOKEN,
      cache,
    });
    return app.fetch(request, ctx);
  },
};

export default worker;
