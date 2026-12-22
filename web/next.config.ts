import type { NextConfig } from "next";

/**
 * In production the web app proxies /api/* to the API (set API_PROXY_TARGET, e.g. https://rentora-api.onrender.com).
 * The browser then talks to one origin, so the refresh-token cookie is first-party and CORS isn't involved.
 * Locally, leave it unset and the browser calls NEXT_PUBLIC_API_URL (default http://localhost:8081) directly.
 */
const apiProxyTarget = process.env.API_PROXY_TARGET?.replace(/\/+$/, "");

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
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
          { key: "X-Frame-Options", value: "DENY" },
          { key: "Permissions-Policy", value: "camera=(self), geolocation=(), microphone=()" },
        ],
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
