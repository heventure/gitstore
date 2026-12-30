import type { CacheStatus, KVStoreLike } from "./types.ts";

export interface CacheEnvelope<T> {
  value: T;
  storedAt: number;
  expiresAt: number;
  staleUntil: number;
}

export interface CacheReadResult<T> {
  value: T;
  status: Extract<CacheStatus, "HIT" | "STALE">;
  cachedAt: string;
}

export interface CacheOptions {
  kv?: KVStoreLike;
  now?: () => number;
  maxMemoryEntries?: number;
}

const DEFAULT_MAX_MEMORY_ENTRIES = 250;

function isValidEnvelope<T>(raw: unknown): raw is CacheEnvelope<T> {
  if (!raw || typeof raw !== "object") {
    return false;
  }
  const candidate = raw as Partial<CacheEnvelope<T>>;
  return (
    "value" in candidate &&
    typeof candidate.storedAt === "number" &&
    typeof candidate.expiresAt === "number" &&
    typeof candidate.staleUntil === "number"
  );
}

export class HybridCache {
  private readonly memory: Map<string, CacheEnvelope<unknown>>;
  private readonly kv: KVStoreLike | undefined;
  private readonly now: () => number;
  private readonly maxMemoryEntries: number;

  constructor(options: CacheOptions = {}) {
    this.memory = new Map();
    this.kv = options.kv;
    this.now = options.now ?? (() => Date.now());
    this.maxMemoryEntries = options.maxMemoryEntries ?? DEFAULT_MAX_MEMORY_ENTRIES;
  }

  async get<T>(key: string, allowStale = false): Promise<CacheReadResult<T> | null> {
    const current = this.now();
    const memEntry = this.memory.get(key) as CacheEnvelope<T> | undefined;
    if (memEntry) {
      if (current < memEntry.expiresAt) {
        return {
          value: memEntry.value,
          status: "HIT",
          cachedAt: new Date(memEntry.storedAt).toISOString(),
        };
      }
      if (allowStale && current < memEntry.staleUntil) {
        return {
          value: memEntry.value,
          status: "STALE",
          cachedAt: new Date(memEntry.storedAt).toISOString(),
        };
      }
      if (current >= memEntry.staleUntil) {
        this.memory.delete(key);
      }
    }

    if (this.kv) {
      try {
        const raw = await this.kv.get(key);
        if (raw) {
          const parsed: unknown = JSON.parse(raw);
          if (isValidEnvelope<T>(parsed)) {
            this.setMemory(key, parsed);
            if (current < parsed.expiresAt) {
              return {
                value: parsed.value,
                status: "HIT",
                cachedAt: new Date(parsed.storedAt).toISOString(),
              };
            }
            if (allowStale && current < parsed.staleUntil) {
              return {
                value: parsed.value,
                status: "STALE",
                cachedAt: new Date(parsed.storedAt).toISOString(),
              };
            }
          }
        }
      } catch {
        // Gracefully degrade when KV is temporarily unavailable or payload is malformed.
      }
    }

    return null;
  }

  async set<T>(
    key: string,
    value: T,
    ttlSeconds: number,
    staleTtlSeconds = ttlSeconds * 6
  ): Promise<void> {
    const storedAt = this.now();
    const effectiveStaleTtl = Math.max(ttlSeconds, staleTtlSeconds);
    const envelope: CacheEnvelope<T> = {
      value,
      storedAt,
      expiresAt: storedAt + ttlSeconds * 1000,
      staleUntil: storedAt + effectiveStaleTtl * 1000,
    };

    this.setMemory(key, envelope);

    if (this.kv) {
      try {
        await this.kv.put(key, JSON.stringify(envelope), {
          expirationTtl: Math.max(60, Math.ceil(effectiveStaleTtl)),
        });
      } catch {
        // Ignore KV write failures so requests still succeed from origin or memory cache.
      }
    }
  }

  private setMemory<T>(key: string, envelope: CacheEnvelope<T>): void {
    if (this.memory.has(key)) {
      this.memory.delete(key);
    } else if (this.memory.size >= this.maxMemoryEntries) {
      const oldestKey = this.memory.keys().next().value;
      if (oldestKey !== undefined) {
        this.memory.delete(oldestKey);
      }
    }
    this.memory.set(key, envelope);
  }
}

export const CACHE_TTL = {
  DISCOVER_SECONDS: 600,
  DISCOVER_STALE_SECONDS: 86_400,
  RANKINGS_SECONDS: 600,
  RANKINGS_STALE_SECONDS: 86_400,
  SEARCH_SECONDS: 300,
  SEARCH_STALE_SECONDS: 3_600,
  INSPECT_SECONDS: 300,
  INSPECT_STALE_SECONDS: 21_600,
} as const;
