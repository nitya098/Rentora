import { ApiError, CLIENT_HEADER, request, requestBlob } from "@/lib/api";
import type { Session } from "./types";

/**
 * Holds the access token in memory (never localStorage, so injected scripts can't read it from storage)
 * and refreshes it through the HttpOnly cookie when it expires.
 *
 * Kept outside React so plain functions can call the API too; the React context wraps it.
 */
export class SessionClient {
  private accessToken: string | null = null;
  /**
   * Shared by every client on the page: React can mount the auth provider more than once (e.g. around
   * Suspense), and two simultaneous refreshes with the same cookie would look like token theft.
   */
  private static refreshing: Promise<Session | null> | null = null;
  private onChange: (session: Session | null) => void;

  constructor(onChange: (session: Session | null) => void) {
    this.onChange = onChange;
  }

  setSession(session: Session | null) {
    this.accessToken = session?.accessToken ?? null;
    this.onChange(session);
  }

  /**
   * Swaps the refresh cookie for a new session. Concurrent callers share one request, because the
   * server rotates the token on every refresh and treats a reused token as theft.
   */
  refresh(): Promise<Session | null> {
    if (!SessionClient.refreshing) {
      SessionClient.refreshing = request<Session>("/api/v1/auth/refresh", { method: "POST", headers: CLIENT_HEADER })
        .catch((error: unknown) => {
          if (error instanceof ApiError && (error.status === 401 || error.status === 403)) return null;
          throw error;
        })
        .finally(() => {
          SessionClient.refreshing = null;
        });
    }
    return SessionClient.refreshing.then((session) => {
      this.setSession(session);
      return session;
    });
  }

  /** Authenticated request. On a 401 it refreshes once and retries, so expiry is invisible to the user. */
  async fetch<T>(path: string, init: Parameters<typeof request>[1] = {}): Promise<T> {
    if (!this.accessToken) await this.refresh();
    try {
      return await request<T>(path, { ...init, token: this.accessToken });
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 401) throw error;
      const session = await this.refresh();
      if (!session) throw error;
      return request<T>(path, { ...init, token: session.accessToken });
    }
  }

  /** Authenticated download with the same refresh-and-retry behaviour as {@link fetch}. */
  async download(path: string): Promise<{ blob: Blob; filename: string | null }> {
    if (!this.accessToken) await this.refresh();
    try {
      return await requestBlob(path, this.accessToken);
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 401) throw error;
      const session = await this.refresh();
      if (!session) throw error;
      return requestBlob(path, session.accessToken);
    }
  }

  async logout() {
    try {
      await request<void>("/api/v1/auth/logout", { method: "POST", headers: CLIENT_HEADER });
    } finally {
      this.setSession(null);
    }
  }
}
