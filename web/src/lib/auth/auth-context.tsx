"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { SessionClient } from "./session-client";
import type { Session, User } from "./types";

type AuthStatus = "loading" | "authenticated" | "anonymous";

type AuthContextValue = {
  status: AuthStatus;
  user: User | null;
  /** Call after a successful code verification. */
  signIn: (session: Session) => void;
  signOut: () => Promise<void>;
  /** Replace the cached user after a profile change. */
  updateUser: (user: User) => void;
  /** Authenticated API call with transparent token refresh. */
  api: SessionClient["fetch"];
  /** Authenticated file download, saved by the browser. */
  download: (path: string, fallbackName: string) => Promise<void>;
};

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>("loading");
  const [user, setUser] = useState<User | null>(null);

  const [client] = useState(
    () =>
      new SessionClient((session) => {
        setUser(session?.user ?? null);
        setStatus(session ? "authenticated" : "anonymous");
      }),
  );

  // On first load, try to restore the session from the refresh cookie.
  useEffect(() => {
    client.refresh().catch(() => setStatus("anonymous"));
  }, [client]);

  const signIn = useCallback((session: Session) => client.setSession(session), [client]);
  const signOut = useCallback(() => client.logout(), [client]);
  const api = useCallback<SessionClient["fetch"]>((path, init) => client.fetch(path, init), [client]);
  const download = useCallback(
    async (path: string, fallbackName: string) => {
      const { blob, filename } = await client.download(path);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = filename ?? fallbackName;
      document.body.appendChild(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 10_000);
    },
    [client],
  );

  const value = useMemo<AuthContextValue>(
    () => ({ status, user, signIn, signOut, updateUser: setUser, api, download }),
    [status, user, signIn, signOut, api, download],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used inside <AuthProvider>");
  return context;
}
