import axios from "axios";
import type { AxiosError } from "axios";
import type { InternalAxiosRequestConfig } from "axios";

const API_BASE = "http://localhost:8080/api";
const TOKEN_KEY = "splitease_token";

export default axios;
export const getToken = (): string | null => {
  if (typeof window === "undefined") return null;
  return localStorage.getItem(TOKEN_KEY);
};

export const setToken = (token: string): void => {
  if (typeof window === "undefined") return;
  localStorage.setItem(TOKEN_KEY, token);
};

export const removeToken = (): void => {
  if (typeof window === "undefined") return;
  localStorage.removeItem(TOKEN_KEY);
};

export type { AxiosError };
