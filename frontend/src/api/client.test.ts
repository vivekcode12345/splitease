import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

interface FakeConfig {
  url: string;
  headers: Record<string, string>;
  _retry?: boolean;
}

type RejectedHandler = (error: {
  config: FakeConfig;
  response: { status: number };
}) => Promise<unknown>;

const mocks = vi.hoisted(() => {
  const handlers: { responseRejected: RejectedHandler | null } = {
    responseRejected: null,
  };
  const instance = {
    interceptors: {
      request: { use: vi.fn() },
      response: {
        use: vi.fn((_fulfilled: unknown, rejected: RejectedHandler) => {
          handlers.responseRejected = rejected;
        }),
      },
    },
    request: vi.fn(),
    get: vi.fn(),
    post: vi.fn(),
  };
  return { handlers, instance, post: vi.fn() };
});

vi.mock("axios", () => ({
  default: { create: vi.fn(() => mocks.instance), post: mocks.post },
}));

import {
  clearLegacyStoredToken,
  getToken,
  refreshAccessToken,
  removeToken,
  setToken,
} from "./client";

beforeEach(() => {
  vi.clearAllMocks();
  removeToken();
  localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

const unauthorized = (config: FakeConfig) => ({
  config,
  response: { status: 401 },
});

describe("access token storage", () => {
  it("keeps the token only in memory and removes the legacy stored key", () => {
    localStorage.setItem("splitease_token", "legacy-token");
    clearLegacyStoredToken();
    expect(localStorage.getItem("splitease_token")).toBeNull();

    setToken("memory-token");
    expect(getToken()).toBe("memory-token");
    expect(localStorage.getItem("splitease_token")).toBeNull();

    removeToken();
    expect(getToken()).toBeNull();
  });
});

describe("single-flight refresh", () => {
  it("shares one refresh request across parallel callers", async () => {
    let resolvePost: ((value: { data: { token: string } }) => void) | undefined;
    mocks.post.mockImplementation(
      () =>
        new Promise<{ data: { token: string } }>((resolve) => {
          resolvePost = resolve;
        }),
    );

    const pending = [refreshAccessToken(), refreshAccessToken(), refreshAccessToken()];
    expect(mocks.post).toHaveBeenCalledTimes(1);
    resolvePost?.({ data: { token: "fresh-token" } });

    await expect(Promise.all(pending)).resolves.toEqual([
      "fresh-token",
      "fresh-token",
      "fresh-token",
    ]);
    expect(getToken()).toBe("fresh-token");
  });

  it("retries the refresh once after REFRESH_IN_PROGRESS", async () => {
    mocks.post
      .mockRejectedValueOnce({
        response: { status: 409, data: { code: "REFRESH_IN_PROGRESS" } },
      })
      .mockResolvedValueOnce({ data: { token: "after-retry" } });

    await expect(refreshAccessToken()).resolves.toBe("after-retry");
    expect(mocks.post).toHaveBeenCalledTimes(2);
  });

  it("clears the token when refresh fails", async () => {
    setToken("stale-token");
    mocks.post.mockRejectedValue({
      response: { status: 401, data: { code: "INVALID_REFRESH_TOKEN" } },
    });

    await expect(refreshAccessToken()).resolves.toBeNull();
    expect(getToken()).toBeNull();
  });
});

describe("401 response interceptor", () => {
  it("refreshes once for three parallel 401s and retries each request", async () => {
    const handler = mocks.handlers.responseRejected;
    expect(handler).not.toBeNull();
    mocks.post.mockResolvedValue({ data: { token: "fresh-token" } });
    mocks.instance.request.mockResolvedValue({ data: "ok" });

    const configs: FakeConfig[] = [
      { url: "/groups", headers: {} },
      { url: "/groups", headers: {} },
      { url: "/groups", headers: {} },
    ];
    const results = await Promise.all(
      configs.map((config) => handler?.(unauthorized(config))),
    );

    expect(mocks.post).toHaveBeenCalledTimes(1);
    expect(mocks.instance.request).toHaveBeenCalledTimes(3);
    expect(results).toEqual([{ data: "ok" }, { data: "ok" }, { data: "ok" }]);
    for (const config of configs) {
      expect(config._retry).toBe(true);
      expect(config.headers.Authorization).toBe("Bearer fresh-token");
    }
  });

  it("retries the original request only once", async () => {
    const handler = mocks.handlers.responseRejected;
    expect(handler).not.toBeNull();
    mocks.post.mockResolvedValue({ data: { token: "fresh-token" } });
    const secondFailure = unauthorized({ url: "/groups", headers: {} });
    mocks.instance.request.mockRejectedValue(secondFailure);

    await expect(
      handler?.(unauthorized({ url: "/groups", headers: {} })),
    ).rejects.toBe(secondFailure);
    expect(mocks.post).toHaveBeenCalledTimes(1);
    expect(mocks.instance.request).toHaveBeenCalledTimes(1);

    mocks.post.mockClear();
    await expect(
      handler?.({
        config: { url: "/groups", headers: {}, _retry: true },
        response: { status: 401 },
      }),
    ).rejects.toBeDefined();
    expect(mocks.post).not.toHaveBeenCalled();
  });
});
