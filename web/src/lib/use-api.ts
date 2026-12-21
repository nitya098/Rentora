"use client";

import { useCallback, useEffect, useState } from "react";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";

type State<T> = { data: T | null; error: string | null; loading: boolean; notFound: boolean };

/** Loads a GET endpoint with the signed-in user's token. `setData` lets mutations update the cache. */
export function useApiResource<T>(path: string | null) {
  const { api } = useAuth();
  const [state, setState] = useState<State<T>>({ data: null, error: null, loading: true, notFound: false });

  const load = useCallback(async () => {
    if (!path) return;
    setState((s) => ({ ...s, loading: true, error: null }));
    try {
      const data = await api<T>(path);
      setState({ data, error: null, loading: false, notFound: false });
    } catch (e) {
      const notFound = typeof e === "object" && e !== null && "status" in e && (e as { status: number }).status === 404;
      setState({ data: null, error: errorMessage(e), loading: false, notFound });
    }
  }, [api, path]);

  useEffect(() => {
    // Initial fetch for this path; data arrives asynchronously.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void load();
  }, [load]);

  const setData = useCallback((data: T) => setState({ data, error: null, loading: false, notFound: false }), []);

  return { ...state, reload: load, setData };
}
