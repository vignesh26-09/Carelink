import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

export default defineConfig({
  plugins: [react(), tailwindcss()],
  test: { environment: "jsdom", include: ["unit/**/*.test.ts", "src/**/*.test.ts", "src/**/*.test.tsx"], setupFiles: ["./src/test/setup.ts"] },
  server: {
    port: 5173,
    // Permit temporary zrok review links while retaining Vite's host check.
    allowedHosts: [".shares.zrok.io"],
    proxy: {
      "/api": "http://localhost:1327",
      "/assets/hospitals": "http://localhost:1327",
      "/oauth2": "http://localhost:1327",
      "/login/oauth2": "http://localhost:1327"
    }
  }
});
