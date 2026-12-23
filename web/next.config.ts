import type { NextConfig } from "next";

/**
 * In production the web app proxies /api/* to the API (set API_PROXY_TARGET, e.g. https://rentora-api.onrender.com).
 * The browser then talks to one origin, so the refresh-token cookie is first-party and CORS isn't involved.
 * Locally, leave it unset and the browser calls NEXT_PUBLIC_API_URL (default http://localhost:8081) directly.
 */
const apiProxyTarget = process.env.API_PROXY_TARGET?.replace(/\/+$/, "");

/**
 * Content Security Policy. Scripts and styles may be inline (Next.js injects its bootstrap inline), but only
 * from this origin and Razorpay Checkout; the API, photos and Razorpay are the only other places the page may
 * talk to. Pages can't be framed, and forms only post here. (ADR 0013)
 */
function contentSecurityPolicy(): string {
  const api = apiProxyTarget ? "" : (process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8081").replace(/\/+$/, "");
  const dev = process.env.NODE_ENV !== "production";
  const razorpay = "https://checkout.razorpay.com https://api.razorpay.com";
  return [
    "default-src 'self'",
    "worker-src 'self'",
    "manifest-src 'self'",
    `script-src 'self' 'unsafe-inline' https://checkout.razorpay.com${dev ? " 'unsafe-eval'" : ""}`,
    "style-src 'self' 'unsafe-inline'",
    `img-src 'self' data: blob: ${api}`.trim(),
    "font-src 'self'",
    `connect-src 'self' ${api} ${razorpay}${dev ? " ws:" : ""}`.replace(/\s+/g, " ").trim(),
    `frame-src ${razorpay}`,
    "frame-ancestors 'none'",
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'self'",
  ].join("; ");
}

const nextConfig: NextConfig = {
  // With the proxy on, API calls are same-origin: relative URLs like /api/v1/me.
  env: apiProxyTarget ? { NEXT_PUBLIC_API_URL: "" } : {},
  async rewrites() {
    return apiProxyTarget ? [{ source: "/api/:path*", destination: `${apiProxyTarget}/api/:path*` }] : [];
  },
  async headers() {
    return [
      {
        source: "/:path*",
        headers: [
          { key: "Content-Security-Policy", value: contentSecurityPolicy() },
          { key: "Strict-Transport-Security", value: "max-age=31536000; includeSubDomains" },
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
          { key: "X-Frame-Options", value: "DENY" },
          { key: "Permissions-Policy", value: "camera=(self), geolocation=(), microphone=()" },
        ],
      },
      {
        // The browser checks for a new service worker on every visit; never let a CDN or the HTTP cache hold it.
        source: "/sw.js",
        headers: [{ key: "Cache-Control", value: "no-cache, no-store, must-revalidate" }],
      },
    ];
  },
  // Self-contained server bundle for Docker and Render deployments.
  // Explaining an agreement with an AI model can take most of a minute; the default proxy timeout is 30 s.
  experimental: { proxyTimeout: 120_000 },
  output: "standalone",
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
