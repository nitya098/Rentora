"use client";

import { useEffect } from "react";

/**
 * Registers the service worker (public/sw.js) in production builds only, so development never serves stale code.
 * The worker caches the app's static files and an offline page, never API responses or anything personal.
 */
export function ServiceWorker() {
  useEffect(() => {
    if (process.env.NODE_ENV !== "production" || !("serviceWorker" in navigator)) return;
    navigator.serviceWorker.register("/sw.js", { scope: "/", updateViaCache: "none" }).catch(() => undefined);
  }, []);
  return null;
}
