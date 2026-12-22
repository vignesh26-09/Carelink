import type { paths } from "./generated/api";
import type { AuthResult } from "./types";

export type RequestOptions = RequestInit & { asBlob?: boolean };
export type Api = {
  (path: string, options: RequestOptions & { asBlob: true }): Promise<Blob>;
  <T = unknown>(path: string, options?: RequestOptions): Promise<T>;
};
export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
    public code?: string,
    public traceId?: string,
    public retryAfterSeconds?: number,
  ) {
    super(message);
    this.name = "ApiError";
  }
}
function isPublic(path: string, method: string) {
  const route = path.split("?")[0].replace(/^\/api\/v1\//, "/api/");
  return (
    [
      "/api/auth/login",
      "/api/auth/register",
      "/api/auth/register-doctor",
      "/api/auth/verify-otp",
      "/api/auth/resend-otp",
      "/api/auth/google/exchange",
      "/api/auth/google/complete-profile",
      "/api/auth/mfa/verify",
      "/api/auth/refresh",
      "/api/auth/logout",
      "/api/public/impact",
    ].includes(route) ||
    (method === "POST" && route.startsWith("/api/auth/email-code/")) ||
    (method === "GET" && /^\/api\/(hospitals|doctors)(?:\/[^/]+)?$/.test(route))
  );
}
function idempotent(path: string, method: string) {
  return (
    method === "POST" &&
    /^\/api\/v1\/(?:appointments(?:\/[^/]+\/(?:cancel|reschedule|demo-pay))?|staff\/walk-in)$/.test(
      path.split("?")[0],
    )
  );
}
type CachedResponse = { etag: string; data: unknown };
export class ApiClient {
  private token: string | null = null;
  private renewal: Promise<string | null> | null = null;
  private readonly etags = new Map<string, CachedResponse>();
  onUnauthorized: () => void = () => {};
  onMutation: (path: string) => void = () => {};
  get accessToken() {
    return this.token;
  }
  establish(token: string) {
    this.etags.clear();
    this.token = token;
  }
  clear() {
    this.token = null;
    this.etags.clear();
  }
  async refresh(): Promise<string | null> {
    if (!this.renewal) {
      const rotate = async () => {
        const response = await fetch(
          new URL("/api/v1/auth/refresh", window.location.origin),
          {
            method: "POST",
            headers: { "X-CareLink-CSRF": "1" },
            credentials: "same-origin",
          },
        );
        if (!response.ok) return null;
        const result: AuthResult = await response.json();
        this.token = result.token ?? null;
        return this.token;
      };
      const operation = navigator.locks
        ? navigator.locks.request("carelink-refresh", rotate)
        : rotate();
      this.renewal = Promise.resolve(operation).finally(() => {
        this.renewal = null;
      });
    }
    return this.renewal;
  }
  readonly request: Api = async <T = unknown>(
    path: string,
    options: RequestOptions = {},
  ) => {
    const { asBlob, ...init } = options;
    const method = (init.method ?? "GET").toUpperCase();
    const publicRequest = isPublic(path, method);
    const headers = new Headers(init.headers);
    if (init.body && !(init.body instanceof FormData))
      headers.set("Content-Type", "application/json");
    if (idempotent(path, method) && !headers.has("Idempotency-Key"))
      headers.set(
        "Idempotency-Key",
        Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) =>
          byte.toString(16).padStart(2, "0"),
        ).join(""),
      );
    const cached =
      method === "GET" && !asBlob ? this.etags.get(path) : undefined;
    if (cached) headers.set("If-None-Match", cached.etag);
    const send = (token: string | null) => {
      const requestHeaders = new Headers(headers);
      if (token && !publicRequest)
        requestHeaders.set("Authorization", `Bearer ${token}`);
      const url = new URL(path, window.location.origin);
      if (url.origin !== window.location.origin)
        throw new Error("Cross-origin API requests are not allowed.");
      return fetch(url, {
        ...init,
        method,
        headers: requestHeaders,
        credentials: "same-origin",
        cache: "no-store",
      });
    };
    const original = this.token;
    let response = await send(original);
    if (response.status === 401 && !publicRequest) {
      const renewed =
        this.token && this.token !== original
          ? this.token
          : await this.refresh();
      if (renewed) response = await send(renewed);
    }
    if (response.status === 304 && cached) return cached.data as T;
    if (!response.ok) {
      const problem = (await response.json().catch(() => null)) as {
        error?: string;
        detail?: string;
        code?: string;
        traceId?: string;
        retryAfterSeconds?: number;
      } | null;
      if (response.status === 401 && !publicRequest) {
        this.clear();
        this.onUnauthorized();
      }
      const retryAfterHeader = Number(response.headers.get("Retry-After"));
      const retryAfterSeconds =
        problem?.retryAfterSeconds ??
        (Number.isFinite(retryAfterHeader) && retryAfterHeader > 0
          ? retryAfterHeader
          : undefined);
      throw new ApiError(
        response.status,
        problem?.detail ??
          problem?.error ??
          `Request failed (${response.status}). Please try again.`,
        problem?.code,
        problem?.traceId,
        retryAfterSeconds,
      );
    }
    if (method !== "GET" && method !== "HEAD") {
      this.etags.clear();
      this.onMutation(path);
    }
    if (asBlob) return (await response.blob()) as T;
    const text = await response.text();
    const data: unknown = text ? JSON.parse(text) : null;
    const etag = response.headers.get("ETag");
    if (etag && method === "GET") {
      if (this.etags.size >= 100)
        this.etags.delete(this.etags.keys().next().value!);
      this.etags.set(path, { etag, data });
    }
    return data as T;
  };
}
export const apiClient = new ApiClient();
// Typed versioned GETs use the response contract generated from the backend OpenAPI document.
type JsonResponse<P extends keyof paths> = paths[P] extends {
  get: { responses: { 200: { content: infer C } } };
}
  ? C[keyof C]
  : never;
export function getEndpoint<P extends keyof paths & string>(
  api: Api,
  path: P,
  query?: URLSearchParams,
  signal?: AbortSignal,
): Promise<JsonResponse<P>> {
  return api<JsonResponse<P>>(path + (query?.size ? `?${query}` : ""), {
    signal,
  });
}
