import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  classifySearchInput,
  detectAbiFromFilename,
  evaluateAbiCompatibility,
  inspectReleases,
  isApkAssetName,
  parseAbiList,
} from "../src/parser.ts";
import type { RawGitHubRelease } from "../src/types.ts";

describe("classifySearchInput", () => {
  it("parses direct repository URLs and variants", () => {
    assert.deepEqual(
      classifySearchInput("https://github.com/mihonapp/mihon"),
      { kind: "direct_repo", owner: "mihonapp", repo: "mihon" }
    );
    assert.deepEqual(
      classifySearchInput("https://github.com/TeamNewPipe/NewPipe/releases/tag/v0.27.6"),
      { kind: "direct_repo", owner: "TeamNewPipe", repo: "NewPipe", releaseTag: "v0.27.6" }
    );
    assert.deepEqual(
      classifySearchInput("github.com/localsend/localsend.git?tab=readme#top"),
      { kind: "direct_repo", owner: "localsend", repo: "localsend" }
    );
    assert.deepEqual(
      classifySearchInput("git@github.com:JunkFood02/Seal.git"),
      { kind: "direct_repo", owner: "JunkFood02", repo: "Seal" }
    );
    assert.deepEqual(
      classifySearchInput("ImranR98/Obtainium"),
      { kind: "direct_repo", owner: "ImranR98", repo: "Obtainium" }
    );
  });

  it("parses author URLs, @mentions, and explicit author mode", () => {
    assert.deepEqual(classifySearchInput("@mihonapp"), {
      kind: "author",
      owner: "mihonapp",
    });
    assert.deepEqual(classifySearchInput("https://github.com/RikkaApps"), {
      kind: "author",
      owner: "RikkaApps",
    });
    assert.deepEqual(classifySearchInput("JunkFood02", "author"), {
      kind: "author",
      owner: "JunkFood02",
    });
    assert.deepEqual(classifySearchInput("https://github.com/TeamNewPipe/NewPipe", "author"), {
      kind: "author",
      owner: "TeamNewPipe",
    });
  });

  it("does not misclassify reserved GitHub paths or plain keywords", () => {
    assert.deepEqual(classifySearchInput("https://github.com/explore"), {
      kind: "search",
      query: "https://github.com/explore",
    });
    assert.deepEqual(classifySearchInput("manga reader android"), {
      kind: "search",
      query: "manga reader android",
    });
    assert.deepEqual(classifySearchInput("https://github.com/mihonapp", "repo"), {
      kind: "search",
      query: "https://github.com/mihonapp",
    });
  });
});

describe("ABI detection and matching", () => {
  it("detects common ABI tags accurately without substring false positives", () => {
    assert.equal(detectAbiFromFilename("mihon-arm64-v8a-v0.17.1.apk"), "arm64-v8a");
    assert.equal(detectAbiFromFilename("app-aarch64-release.apk"), "arm64-v8a");
    assert.equal(detectAbiFromFilename("app-arm64-v1.0.apk"), "arm64-v8a");
    assert.equal(detectAbiFromFilename("app-v8a.apk"), "arm64-v8a");

    assert.equal(detectAbiFromFilename("app-armeabi-v7a-release.apk"), "armeabi-v7a");
    assert.equal(detectAbiFromFilename("app-armv7.apk"), "armeabi-v7a");
    assert.equal(detectAbiFromFilename("app-v7a.apk"), "armeabi-v7a");
    assert.equal(detectAbiFromFilename("app-arm32.apk"), "armeabi-v7a");

    assert.equal(detectAbiFromFilename("app-x86_64-release.apk"), "x86_64");
    assert.equal(detectAbiFromFilename("app-amd64.apk"), "x86_64");
    assert.equal(detectAbiFromFilename("app-x86-release.apk"), "x86");
    assert.equal(detectAbiFromFilename("app-i686.apk"), "x86");

    assert.equal(detectAbiFromFilename("app-universal-release.apk"), "universal");
    assert.equal(detectAbiFromFilename("app-all.apk"), "universal");
    assert.equal(detectAbiFromFilename("app-noarch.apk"), "universal");
    assert.equal(detectAbiFromFilename("app-fat.apk"), "universal");

    // Non-ABI filenames should stay unknown (no false matches on 'install' / 'format' / 'v1.8.0')
    assert.equal(detectAbiFromFilename("my-install-format-v1.8.0.apk"), "unknown");
  });

  it("filters APK asset names strictly", () => {
    assert.equal(isApkAssetName("app-release.APK"), true);
    assert.equal(isApkAssetName("app-release.apk.sha256"), false);
    assert.equal(isApkAssetName("app-release.apk.asc"), false);
    assert.equal(isApkAssetName("app-linux.AppImage"), false);
  });

  it("normalizes ABI lists and scores compatibility properly", () => {
    assert.deepEqual(parseAbiList(null), ["arm64-v8a", "armeabi-v7a"]);
    assert.deepEqual(parseAbiList("arm64,armv7,amd64"), [
      "arm64-v8a",
      "armeabi-v7a",
      "x86_64",
    ]);

    assert.equal(
      evaluateAbiCompatibility("arm64-v8a", ["arm64-v8a", "armeabi-v7a"]).compatibility,
      "EXACT_MATCH"
    );
    assert.equal(
      evaluateAbiCompatibility("armeabi-v7a", ["arm64-v8a", "armeabi-v7a"]).compatibility,
      "FALLBACK_COMPATIBLE"
    );
    assert.equal(
      evaluateAbiCompatibility("universal", ["arm64-v8a"]).compatibility,
      "UNIVERSAL"
    );
    assert.equal(
      evaluateAbiCompatibility("unknown", ["arm64-v8a"]).compatibility,
      "UNIVERSAL"
    );
    assert.equal(
      evaluateAbiCompatibility("x86_64", ["arm64-v8a", "armeabi-v7a"]).compatibility,
      "INCOMPATIBLE"
    );
  });
});

describe("inspectReleases", () => {
  it("returns NO_RELEASES when no releases exist or only prereleases are hidden", () => {
    const empty = inspectReleases([], ["arm64-v8a"], false);
    assert.equal(empty.apkStatus, "NO_RELEASES");
    assert.equal(empty.recommendedApk, null);
    assert.equal(empty.latestRelease, null);

    const onlyPre: RawGitHubRelease[] = [
      {
        id: 1,
        tag_name: "v2.0.0-beta.1",
        prerelease: true,
        published_at: "2026-12-20T00:00:00.000Z",
        assets: [
          {
            id: 11,
            name: "app-arm64-v8a.apk",
            size: 1024,
            browser_download_url: "https://example.com/pre.apk",
          },
        ],
      },
    ];
    const hidden = inspectReleases(onlyPre, ["arm64-v8a"], false);
    assert.equal(hidden.apkStatus, "NO_RELEASES");
    assert.match(hidden.statusMessage, /预发布/);

    const shown = inspectReleases(onlyPre, ["arm64-v8a"], true);
    assert.equal(shown.apkStatus, "COMPATIBLE_FOUND");
    assert.equal(shown.recommendedApk?.releaseTag, "v2.0.0-beta.1");
  });

  it("returns NO_APK_ASSETS when releases contain only non-APK files", () => {
    const releases: RawGitHubRelease[] = [
      {
        id: 2,
        tag_name: "v1.0.0",
        published_at: "2026-12-10T00:00:00.000Z",
        assets: [
          {
            id: 21,
            name: "tool-linux-x64.tar.gz",
            size: 2048,
            browser_download_url: "https://example.com/tool.tar.gz",
          },
          {
            id: 22,
            name: "tool.exe",
            size: 4096,
            browser_download_url: "https://example.com/tool.exe",
          },
        ],
      },
    ];
    const result = inspectReleases(releases, ["arm64-v8a"], false);
    assert.equal(result.apkStatus, "NO_APK_ASSETS");
    assert.equal(result.recommendedApk, null);
    assert.equal(result.latestRelease?.tagName, "v1.0.0");
    assert.equal(result.latestRelease?.totalAssetCount, 2);
  });

  it("returns NO_COMPATIBLE_ABI when only mismatched APK architectures exist", () => {
    const releases: RawGitHubRelease[] = [
      {
        id: 3,
        tag_name: "v1.2.0",
        published_at: "2026-12-15T00:00:00.000Z",
        assets: [
          {
            id: 31,
            name: "app-x86_64-release.apk",
            size: 5000,
            browser_download_url: "https://example.com/x86_64.apk",
          },
          {
            id: 32,
            name: "app-x86-release.apk",
            size: 4500,
            browser_download_url: "https://example.com/x86.apk",
          },
        ],
      },
    ];
    const result = inspectReleases(releases, ["arm64-v8a", "armeabi-v7a"], false);
    assert.equal(result.apkStatus, "NO_COMPATIBLE_ABI");
    assert.equal(result.recommendedApk, null);
    assert.match(result.statusMessage, /x86_64/);
    assert.equal(result.releases[0]?.apkAssets.length, 2);
    assert.equal(result.releases[0]?.apkAssets[0]?.compatibility, "INCOMPATIBLE");
  });

  it("selects EXACT_MATCH over UNIVERSAL and FALLBACK_COMPATIBLE and parses sha256 digest", () => {
    const sampleHash = "a".repeat(64);
    const releases: RawGitHubRelease[] = [
      {
        id: 4,
        tag_name: "v3.0.0",
        published_at: "2026-12-25T00:00:00.000Z",
        assets: [
          {
            id: 41,
            name: "app-armeabi-v7a-release.apk",
            size: 8000,
            browser_download_url: "https://example.com/v7a.apk",
            download_count: 100,
          },
          {
            id: 42,
            name: "app-universal-release.apk",
            size: 12000,
            browser_download_url: "https://example.com/universal.apk",
            download_count: 500,
          },
          {
            id: 43,
            name: "app-arm64-v8a-release.apk",
            size: 9000,
            browser_download_url: "https://example.com/arm64.apk",
            download_count: 300,
            digest: `sha256:${sampleHash}`,
          },
          {
            id: 44,
            name: "app-arm64-v8a-release.apk.sha256",
            size: 64,
            browser_download_url: "https://example.com/arm64.apk.sha256",
          },
        ],
      },
    ];
    const result = inspectReleases(releases, ["arm64-v8a", "armeabi-v7a"], false);
    assert.equal(result.apkStatus, "COMPATIBLE_FOUND");
    assert.equal(result.recommendedApk?.name, "app-arm64-v8a-release.apk");
    assert.equal(result.recommendedApk?.compatibility, "EXACT_MATCH");
    assert.equal(result.recommendedApk?.sha256, sampleHash);
    assert.equal(result.latestRelease?.apkAssets.length, 3);
  });

  it("treats a single untagged APK as UNIVERSAL compatible", () => {
    const releases: RawGitHubRelease[] = [
      {
        id: 5,
        tag_name: "v1.0.0",
        published_at: "2026-12-20T00:00:00.000Z",
        assets: [
          {
            id: 51,
            name: "MyCoolApp-1.0.0.apk",
            size: 7000,
            browser_download_url: "https://example.com/app.apk",
          },
        ],
      },
    ];
    const result = inspectReleases(releases, ["arm64-v8a"], false);
    assert.equal(result.apkStatus, "COMPATIBLE_FOUND");
    assert.equal(result.recommendedApk?.detectedAbi, "unknown");
    assert.equal(result.recommendedApk?.compatibility, "UNIVERSAL");
  });
});
