import react from "@vitejs/plugin-react";
import { fileURLToPath } from "node:url";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: { "@": fileURLToPath(new URL("./src", import.meta.url)) },
  },
  test: {
    environment: "jsdom",
    setupFiles: ["./vitest.setup.ts"],
    include: ["src/**/*.test.{ts,tsx}"],
    // Headroom for slow or heavily loaded machines (all files run in parallel; Windows antivirus scanning adds
    // more). No test should come near it: the slowest takes about 2 s on a busy 2-core machine.
    testTimeout: 15_000,
  },
});
