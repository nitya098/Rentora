/** Base URL of the Rentora API. Set NEXT_PUBLIC_API_URL in web/.env.local; defaults to the local API. */
export const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8081";

/** Sent on cookie-authenticated endpoints (refresh, logout); see ADR 0004. */
export const CLIENT_HEADER = { "X-Rentora-Client": "web" } as const;

export type ApiMeta = {
  name: string;
  version: string;
  environment: string;
};

/** RFC 9457 problem detail returned by the API for every error. */
export type Problem = {
  status: number;
  title?: string;
  detail?: string;
  requestId?: string;
  errors?: Record<string, string>;
};

/** An HTTP error from the API, carrying the user-safe message from the problem detail. */
export class ApiError extends Error {
  readonly status: number;
  readonly problem: Problem;
  readonly retryAfterSeconds: number | null;

  constructor(problem: Problem, retryAfterSeconds: number | null = null) {
    super(problem.detail || problem.title || `Request failed (${problem.status})`);
    this.name = "ApiError";
    this.status = problem.status;
    this.problem = problem;
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

/** Turns network failures into one friendly message instead of "TypeError: Failed to fetch". */
export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  if (error instanceof TypeError) return "Can't reach Rentora right now. Check your connection and try again.";
  return "Something went wrong. Please try again.";
}

type RequestOptions = Omit<RequestInit, "body"> & { json?: unknown; form?: FormData; token?: string | null };

/** Low-level request. Adds JSON headers, sends cookies, and throws {@link ApiError} on non-2xx. */
export async function request<T>(path: string, { json, form, token, headers, ...init }: RequestOptions = {}): Promise<T> {
  const response = await fetch(`${API_URL}${path}`, {
    credentials: "include",
    ...init,
    headers: {
      Accept: "application/json, application/problem+json",
      ...(json !== undefined ? { "Content-Type": "application/json" } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
    // FormData sets its own multipart Content-Type with the boundary.
    body: form ?? (json !== undefined ? JSON.stringify(json) : undefined),
  });

  if (!response.ok) {
    let problem: Problem = { status: response.status };
    try {
      problem = { ...problem, ...((await response.json()) as Problem) };
    } catch {
      // Body wasn't JSON (e.g. a 401 from the security filter); keep the status only.
    }
    const retryAfter = response.headers.get("Retry-After");
    throw new ApiError(problem, retryAfter ? Number(retryAfter) : null);
  }
  if (response.status === 204) return undefined as T;
  // Some successes carry no body (202 Accepted); return undefined rather than fail to parse.
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

/** Turns an API-relative URL (like a signed photo link) into an absolute one. */
export function apiUrl(path: string): string {
  return path.startsWith("http") ? path : `${API_URL}${path}`;
}

/** Authenticated binary download (e.g. a PDF). Throws {@link ApiError} like {@link request}. */
export async function requestBlob(path: string, token: string | null): Promise<{ blob: Blob; filename: string | null }> {
  const response = await fetch(`${API_URL}${path}`, {
    credentials: "include",
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!response.ok) {
    let problem: Problem = { status: response.status };
    try {
      problem = { ...problem, ...((await response.json()) as Problem) };
    } catch {
      // not JSON
    }
    throw new ApiError(problem);
  }
  const disposition = response.headers.get("Content-Disposition") ?? "";
  const match = /filename="?([^";]+)"?/.exec(disposition);
  return { blob: await response.blob(), filename: match ? match[1] : null };
}

export function fetchMeta(signal?: AbortSignal): Promise<ApiMeta> {
  return request<ApiMeta>("/api/v1/meta", { signal, credentials: "omit" });
}
