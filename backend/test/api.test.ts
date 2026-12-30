import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { HybridCache } from "../src/cache.ts";
import { createApp } from "../src/index.ts";
import type {
  DiscoverResponse,
  HealthResponse,
  KVStoreLike,
  RankingsResponse,
  RawGitHubRelease,
  RawGitHubRepo,
  RepoInspectResponse,
  SearchResponse,
} from "../src/types.ts";

function jsonResp(data: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json", ...headers },
  });
}

function makeRepo(overrides: Partial<RawGitHubRepo> = {}): RawGitHubRepo {
  return {
    name: "mihon",
    full_name: "mihonapp/mihon",
    owner: { login: "mihonapp", avatar_url: "https://avatars.githubusercontent.com/u/1?v=4" },
    description: "Free and open source manga reader for Android",
    stargazers_count: 15000,
    forks_count: 700,
    language: "Kotlin",
    license: { spdx_id: "Apache-2.0", name: "Apache License 2.0" },
    topics: ["android", "manga", "apk"],
    html_url: "https://github.com/mihonapp/mihon",
    updated_at: "2026-12-28T00:00:00.000Z",
    pushed_at: "2026-12-28T00:00:00.000Z",
    created_at: "2024-01-13T00:00:00.000Z",
    open_issues_count: 99,
    ...overrides,
  };
}

function makeRelease(overrides: Partial<RawGitHubRelease> = {}): RawGitHubRelease {
  return {
    id: 101,
    tag_name: "v0.17.1",
    name: "Mihon v0.17.1",
    body: "Release notes",
    published_at: "2026-12-27T00:00:00.000Z",
    prerelease: false,
    html_url: "https://github.com/mihonapp/mihon/releases/tag/v0.17.1",
    assets: [
      {
        id: 201,
        name: "mihon-arm64-v8a-v0.17.1.apk",
        size: 42_000_000,
        browser_download_url: "https://github.com/mihonapp/mihon/releases/download/v0.17.1/mihon-arm64-v8a-v0.17.1.apk",
        download_count: 12000,
        digest: `sha256:${"b".repeat(64)}`,
      },
      {
        id: 202,
        name: "mihon-armeabi-v7a-v0.17.1.apk",
        size: 38_000_000,
        browser_download_url: "https://github.com/mihonapp/mihon/releases/download/v0.17.1/mihon-armeabi-v7a-v0.17.1.apk",
        download_count: 4000,
      },
    ],
    ...overrides,
  };
}

describe("GitStore API", () => {
  it("handles /api/health, OPTIONS CORS, and structured request logging", async () => {
    const logs: Record<string, unknown>[] = [];
    const app = createApp({
      githubToken: "ghp_test_token",
      now: () => Date.parse("2026-12-30T08:00:00.000Z"),
      log: (entry) => logs.push(entry),
    });

    const healthRes = await app.fetch(new Request("http://localhost/api/health"));
    assert.equal(healthRes.status, 200);
    assert.equal(healthRes.headers.get("Access-Control-Allow-Origin"), "*");
    const body = (await healthRes.json()) as HealthResponse;
    assert.equal(body.status, "ok");
    assert.equal(body.service, "gitstore-api");
    assert.equal(body.rateLimitConfigured, true);
    assert.equal(body.timestamp, "2026-12-30T08:00:00.000Z");

    assert.equal(logs.length, 1);
    assert.equal(logs[0]?.method, "GET");
    assert.equal(logs[0]?.path, "/api/health");
    assert.equal(logs[0]?.status, 200);

    const optRes = await app.fetch(new Request("http://localhost/api/health", { method: "OPTIONS" }));
    assert.equal(optRes.status, 204);
  });

  it("returns curated /api/discover and caches subsequent requests", async () => {
    const app = createApp({ log: () => {} });
    const first = await app.fetch(new Request("http://localhost/api/discover"));
    assert.equal(first.status, 200);
    assert.equal(first.headers.get("X-Cache"), "MISS");
    const data = (await first.json()) as DiscoverResponse;
    assert.ok(data.featured.length >= 4);
    assert.ok(data.risingPreview.length >= 4);
    assert.ok(data.categories.length >= 6);

    const second = await app.fetch(new Request("http://localhost/api/discover"));
    assert.equal(second.headers.get("X-Cache"), "HIT");
  });

  it("supports /api/rankings live mode, caching, and curated fallback on rate limit", async () => {
    let calls = 0;
    const liveApp = createApp({
      log: () => {},
      fetchFn: async () => {
        calls += 1;
        return jsonResp({
          total_count: 1,
          items: [makeRepo({ stargazers_count: 99999 })],
        });
      },
    });

    const r1 = await liveApp.fetch(
      new Request("http://localhost/api/rankings?type=top_stars&per_page=10")
    );
    assert.equal(r1.status, 200);
    const body1 = (await r1.json()) as RankingsResponse;
    assert.equal(body1.source, "live");
    assert.equal(body1.items[0]?.fullName, "mihonapp/mihon");
    assert.equal(body1.items[0]?.rank, 1);
    assert.equal(body1.items[0]?.badgeText, "热门 #1");
    assert.equal(calls, 1);

    const r2 = await liveApp.fetch(
      new Request("http://localhost/api/rankings?type=top_stars&per_page=10")
    );
    const body2 = (await r2.json()) as RankingsResponse;
    assert.equal(body2.source, "cache");
    assert.equal(r2.headers.get("X-Cache"), "HIT");
    assert.equal(calls, 1);

    // Rate-limited fallback to curated catalog
    const fallbackApp = createApp({
      log: () => {},
      fetchFn: async () =>
        jsonResp({ message: "API rate limit exceeded" }, 403, {
          "x-ratelimit-remaining": "0",
        }),
    });
    const r3 = await fallbackApp.fetch(
      new Request("http://localhost/api/rankings?type=rising&category=media&per_page=5")
    );
    assert.equal(r3.status, 200);
    const body3 = (await r3.json()) as RankingsResponse;
    assert.equal(body3.source, "curated_fallback");
    assert.ok(body3.items.length > 0);
    assert.ok(body3.items.every((item) => item.category === "media"));

    const invalidType = await fallbackApp.fetch(
      new Request("http://localhost/api/rankings?type=invalid_type")
    );
    assert.equal(invalidType.status, 400);
  });

  it("classifies and responds for /api/search direct_repo, author, and keyword modes", async () => {
    const app = createApp({
      log: () => {},
      fetchFn: async (input) => {
        const url = String(input);
        if (url.includes("/repos/mihonapp/mihon")) {
          return jsonResp(makeRepo());
        }
        if (url.includes("/users/TeamNewPipe/repos")) {
          return jsonResp([
            makeRepo({
              name: "NewPipe",
              full_name: "TeamNewPipe/NewPipe",
              owner: { login: "TeamNewPipe" },
              stargazers_count: 34000,
            }),
          ]);
        }
        if (url.includes("/search/repositories")) {
          return jsonResp({
            total_count: 25,
            items: [makeRepo()],
          });
        }
        return jsonResp({ message: "Not Found" }, 404);
      },
    });

    const missing = await app.fetch(new Request("http://localhost/api/search"));
    assert.equal(missing.status, 400);

    const direct = await app.fetch(
      new Request("http://localhost/api/search?q=https://github.com/mihonapp/mihon/releases")
    );
    assert.equal(direct.status, 200);
    const directBody = (await direct.json()) as SearchResponse;
    assert.equal(directBody.kind, "direct_repo");
    if (directBody.kind === "direct_repo") {
      assert.equal(directBody.owner, "mihonapp");
      assert.equal(directBody.repo, "mihon");
      assert.equal(directBody.items.length, 1);
    }

    const author = await app.fetch(new Request("http://localhost/api/search?q=@TeamNewPipe"));
    assert.equal(author.status, 200);
    const authorBody = (await author.json()) as SearchResponse;
    assert.equal(authorBody.kind, "author");
    if (authorBody.kind === "author") {
      assert.equal(authorBody.owner, "TeamNewPipe");
      assert.equal(authorBody.items[0]?.fullName, "TeamNewPipe/NewPipe");
    }

    const keyword = await app.fetch(
      new Request("http://localhost/api/search?q=manga&page=1")
    );
    assert.equal(keyword.status, 200);
    const kwBody = (await keyword.json()) as SearchResponse;
    assert.equal(kwBody.kind, "search");
    if (kwBody.kind === "search") {
      assert.equal(kwBody.query, "manga");
      assert.equal(kwBody.page, 1);
      assert.ok(kwBody.totalCount >= 25);
      assert.ok(kwBody.items.length >= 1);
    }
  });

  it("inspects repositories across all ApkStatus states and serves stale cache on 429", async () => {
    let clock = Date.parse("2026-12-30T08:00:00.000Z");
    let rateLimited = false;
    let releaseScenario: "ok" | "no_releases" | "no_apk" | "incompatible" | "not_found" = "ok";

    const app = createApp({
      now: () => clock,
      log: () => {},
      fetchFn: async (input) => {
        if (rateLimited) {
          return jsonResp({ message: "rate limited" }, 429);
        }
        if (releaseScenario === "not_found") {
          return jsonResp({ message: "Not Found" }, 404);
        }
        const url = String(input);
        if (url.endsWith("/releases?per_page=15")) {
          if (releaseScenario === "no_releases") return jsonResp([]);
          if (releaseScenario === "no_apk") {
            return jsonResp([makeRelease({ assets: [{ id: 1, name: "src.zip", size: 100, browser_download_url: "https://example.com/src.zip" }] })]);
          }
          if (releaseScenario === "incompatible") {
            return jsonResp([makeRelease({ assets: [{ id: 1, name: "app-x86_64.apk", size: 100, browser_download_url: "https://example.com/x64.apk" }] })]);
          }
          return jsonResp([makeRelease()]);
        }
        return jsonResp(makeRepo());
      },
    });

    const okRes = await app.fetch(
      new Request("http://localhost/api/repos/mihonapp/mihon/inspect?abi=arm64-v8a,armeabi-v7a")
    );
    assert.equal(okRes.status, 200);
    assert.equal(okRes.headers.get("X-Cache"), "MISS");
    const okBody = (await okRes.json()) as RepoInspectResponse;
    assert.equal(okBody.apkStatus, "COMPATIBLE_FOUND");
    assert.equal(okBody.recommendedApk?.detectedAbi, "arm64-v8a");
    assert.equal(okBody.recommendedApk?.compatibility, "EXACT_MATCH");

    // Advance past fresh TTL (5m) but within stale TTL (6h), then simulate 429
    clock += 10 * 60 * 1000;
    rateLimited = true;
    const staleRes = await app.fetch(
      new Request("http://localhost/api/repos/mihonapp/mihon/inspect?abi=arm64-v8a,armeabi-v7a")
    );
    assert.equal(staleRes.status, 200);
    assert.equal(staleRes.headers.get("X-Cache"), "STALE");

    // Uncached request while rate-limited returns 429 with Chinese message
    const uncached429 = await app.fetch(
      new Request("http://localhost/api/repos/other/app/inspect?abi=arm64-v8a")
    );
    assert.equal(uncached429.status, 429);

    rateLimited = false;
    releaseScenario = "no_releases";
    const noRel = (await (
      await app.fetch(new Request("http://localhost/api/repos/a/b/inspect"))
    ).json()) as RepoInspectResponse;
    assert.equal(noRel.apkStatus, "NO_RELEASES");

    releaseScenario = "no_apk";
    const noApk = (await (
      await app.fetch(new Request("http://localhost/api/repos/c/d/inspect"))
    ).json()) as RepoInspectResponse;
    assert.equal(noApk.apkStatus, "NO_APK_ASSETS");

    releaseScenario = "incompatible";
    const incompat = (await (
      await app.fetch(new Request("http://localhost/api/repos/e/f/inspect?abi=arm64-v8a"))
    ).json()) as RepoInspectResponse;
    assert.equal(incompat.apkStatus, "NO_COMPATIBLE_ABI");

    releaseScenario = "not_found";
    const missingRepo = await app.fetch(
      new Request("http://localhost/api/repos/missing/repo/inspect")
    );
    assert.equal(missingRepo.status, 404);
  });

  it("supports optional KV binding via HybridCache", async () => {
    const store = new Map<string, string>();
    const kv: KVStoreLike = {
      async get(key: string) {
        return store.get(key) ?? null;
      },
      async put(key: string, value: string) {
        store.set(key, value);
      },
    };
    const cacheA = new HybridCache({ kv, now: () => 1_000_000 });
    await cacheA.set("k1", { ok: true }, 60, 300);

    const cacheB = new HybridCache({ kv, now: () => 1_030_000 });
    const hit = await cacheB.get<{ ok: boolean }>("k1");
    assert.equal(hit?.status, "HIT");
    assert.equal(hit?.value.ok, true);

    const cacheC = new HybridCache({ kv, now: () => 1_120_000 });
    assert.equal(await cacheC.get("k1"), null);
    const stale = await cacheC.get<{ ok: boolean }>("k1", true);
    assert.equal(stale?.status, "STALE");
  });
});
