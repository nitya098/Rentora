import type { MetadataRoute } from "next";

/** Makes Rentora installable (ADR 0019). Colours match the "Calm Ledger" theme: ivory page, navy seal. */
export default function manifest(): MetadataRoute.Manifest {
  return {
    id: "/",
    name: "Rentora — the record both sides trust",
    short_name: "Rentora",
    description:
      "A shared record of your rental's condition, rent and deposit, so move-out deductions are settled with evidence.",
    start_url: "/app",
    scope: "/",
    display: "standalone",
    orientation: "any",
    background_color: "#f8f5ee",
    theme_color: "#f8f5ee",
    categories: ["finance", "productivity", "utilities"],
    icons: [
      { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/icons/maskable-192.png", sizes: "192x192", type: "image/png", purpose: "maskable" },
      { src: "/icons/maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
