import axios, { AxiosError, InternalAxiosRequestConfig } from "axios";
import type { ApiResponse, AuthResponse } from "@/types";

export const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080/api/v1";

const ACCESS_KEY = "hindustan_goods_access_token";
const REFRESH_KEY = "hindustan_goods_refresh_token";
const GUEST_KEY = "hindustan_goods_guest_cart_token";
const GUEST_DIRTY_KEY = "hindustan_goods_has_guest_cart";

export function hasGuestCartItems(): boolean {
  if (typeof window === "undefined") return false;
  return localStorage.getItem(GUEST_DIRTY_KEY) === "1";
}

export function setGuestCartDirty(dirty: boolean) {
  if (typeof window === "undefined") return;
  if (dirty) {
    localStorage.setItem(GUEST_DIRTY_KEY, "1");
  } else {
    localStorage.removeItem(GUEST_DIRTY_KEY);
  }
}

export function getAccessToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem(ACCESS_KEY);
}

export function getRefreshToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem(REFRESH_KEY);
}

export function setAuthTokens(accessToken: string, refreshToken: string) {
  if (typeof window === "undefined") return;
  localStorage.setItem(ACCESS_KEY, accessToken);
  localStorage.setItem(REFRESH_KEY, refreshToken);
}

export function clearAuthTokens() {
  if (typeof window === "undefined") return;
  localStorage.removeItem(ACCESS_KEY);
  localStorage.removeItem(REFRESH_KEY);
}

export function getOrCreateGuestToken(): string {
  if (typeof window === "undefined") return "ssr-guest";
  let token = localStorage.getItem(GUEST_KEY);
  if (!token) {
    token = `gst_${crypto.randomUUID()}`;
    localStorage.setItem(GUEST_KEY, token);
  }
  return token;
}

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    "Content-Type": "application/json",
  },
  timeout: 45000,
});

apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  if (typeof window !== "undefined") {
    const token = getAccessToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    config.headers["X-Guest-Token"] = getOrCreateGuestToken();
  }
  if (typeof FormData !== "undefined" && config.data instanceof FormData) {
    delete config.headers["Content-Type"];
  }
  return config;
});

let refreshPromise: Promise<string | null> | null = null;

async function performRefresh(): Promise<string | null> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) return null;
  try {
    const res = await axios.post<ApiResponse<AuthResponse>>(`${API_BASE_URL}/auth/refresh`, {
      refreshToken,
    });
    const { accessToken, refreshToken: newRefresh } = res.data.data;
    setAuthTokens(accessToken, newRefresh);
    return accessToken;
  } catch {
    clearAuthTokens();
    return null;
  }
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiResponse<unknown>>) => {
    const original = error.config as InternalAxiosRequestConfig & { _retry?: boolean };
    if (error.response?.status === 401 && original && !original._retry && !original.url?.includes("/auth/")) {
      original._retry = true;
      if (!refreshPromise) {
        refreshPromise = performRefresh().finally(() => {
          refreshPromise = null;
        });
      }
      const nextToken = await refreshPromise;
      if (nextToken) {
        original.headers.Authorization = `Bearer ${nextToken}`;
        return apiClient(original);
      }
    }
    return Promise.reject(error);
  }
);

export function extractErrorMessage(err: unknown, fallback = "Something went wrong"): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as ApiResponse<unknown> | undefined;
    if (data?.errors) {
      const first = Object.values(data.errors)[0];
      if (first) return first;
    }
    if (data?.message) return data.message;
    if (err.code === "ECONNABORTED" || err.message.toLowerCase().includes("timeout")) {
      return "Server took too long to respond (it may be waking up or offline). Please try again in a moment.";
    }
    if (!err.response && err.message === "Network Error") {
      return "Unable to reach the backend server. Please verify the Render server is running and CORS allows this site.";
    }
    if (err.message) return err.message;
  }
  if (err instanceof Error) return err.message;
  return fallback;
}
