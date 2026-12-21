"use client";

import { useEffect, useState } from "react";
import { fetchMeta, type ApiMeta } from "@/lib/api";

type Status =
  | { state: "loading" }
  | { state: "up"; meta: ApiMeta }
  | { state: "down"; error: string };

/** Shows whether the browser can reach the API. Useful while setting up the local environment. */
export function ApiStatus() {
  const [status, setStatus] = useState<Status>({ state: "loading" });

  useEffect(() => {
    const controller = new AbortController();
    fetchMeta(controller.signal)
      .then((meta) => setStatus({ state: "up", meta }))
      .catch((error: unknown) => {
        if (controller.signal.aborted) return;
        setStatus({
          state: "down",
          error: error instanceof Error ? error.message : "Unknown error",
        });
      });
    return () => controller.abort();
  }, []);

  if (status.state === "loading") {
    return <p role="status">Checking API…</p>;
  }
  if (status.state === "down") {
    return (
      <p role="status">
        API unreachable ({status.error}). Is the backend running on port 8080?
      </p>
    );
  }
  return (
    <p role="status">
      API connected: {status.meta.name} v{status.meta.version} ({status.meta.environment})
    </p>
  );
}
