import axios from "axios";
import type { AxiosError, InternalAxiosRequestConfig } from "axios";

export const API_BASE = import.meta.env.VITE_API_BASE_URL || "/api";
const LEGACY_TOKEN_KEY = "splitease_token";

let accessToken: string | null = null;

export const getToken = (): string | null => accessToken;

export const setToken = (token: string): void => {
  accessToken = token;
};

export const removeToken = (): void => {
  accessToken = null;
};

export const clearLegacyStoredToken = (): void => {
  if (typeof window === "undefined") return;
  try {
    localStorage.removeItem(LEGACY_TOKEN_KEY);
  } catch {
    // Storage access can throw in restricted contexts; the in-memory token is unaffected.
  }
};

clearLegacyStoredToken();

const apiClient = axios.create({ baseURL: API_BASE, withCredentials: true });

apiClient.interceptors.request.use((config) => {
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});

type RetriableConfig = InternalAxiosRequestConfig & { _retry?: boolean };

let refreshPromise: Promise<string | null> | null = null;
let sessionExpiredHandler: (() => void) | null = null;

export const setSessionExpiredHandler = (
  handler: (() => void) | null,
): void => {
  sessionExpiredHandler = handler;
};

const errorCodeOf = (error: unknown): string | undefined => {
  const candidate = error as { response?: { data?: { code?: unknown } } } | null;
  const code = candidate?.response?.data?.code;
  return typeof code === "string" ? code : undefined;
};

async function rawRefresh(): Promise<string | null> {
  const res = await axios.post(
    `${API_BASE}/auth/refresh`,
    {},
    {
      headers: {
        "Content-Type": "application/json",
        "X-Requested-With": "splitease",
      },
      withCredentials: true,
    },
  );
  const token = (res.data?.token ?? null) as string | null;
  accessToken = token;
  return token;
}

export function refreshAccessToken(): Promise<string | null> {
  if (refreshPromise) return refreshPromise;
  refreshPromise = (async (): Promise<string | null> => {
    try {
      return await rawRefresh();
    } catch (error) {
      if (errorCodeOf(error) === "REFRESH_IN_PROGRESS") {
        await new Promise((resolve) => setTimeout(resolve, 350));
        try {
          return await rawRefresh();
        } catch {
          accessToken = null;
          return null;
        }
      }
      accessToken = null;
      return null;
    } finally {
      refreshPromise = null;
    }
  })();
  return refreshPromise;
}

const isAuthEndpoint = (url: string): boolean =>
  url.includes("/auth/refresh") ||
  url.includes("/auth/login") ||
  url.includes("/auth/register") ||
  url.includes("/auth/logout");

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const config = error.config as RetriableConfig | undefined;
    const status = error.response?.status;
    if (
      status !== 401 ||
      !config ||
      config._retry ||
      isAuthEndpoint(config.url ?? "")
    ) {
      return Promise.reject(error);
    }
    config._retry = true;
    const token = await refreshAccessToken();
    if (!token) {
      sessionExpiredHandler?.();
      return Promise.reject(error);
    }
    if (!config.headers) {
      config.headers = {} as InternalAxiosRequestConfig["headers"];
    }
    config.headers.Authorization = `Bearer ${token}`;
    return apiClient.request(config);
  },
);

export default apiClient;
export type { AxiosError };
