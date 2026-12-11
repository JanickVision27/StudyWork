import path from 'node:path'
import { fileURLToPath } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'

// `__dirname` is unavailable in ESM — derive it from this file's URL.
const dirname = path.dirname(fileURLToPath(import.meta.url))

// https://vite.dev/config/
export default defineConfig({
  plugins: [tailwindcss()],

  // Windows Application Control blocks native Rollup/Rolldown modules here.
  // WASM Rollup is used here. Skip dependency pre-bundling because its scanner
  // requires filesystem access outside the project workspace in this setup.
  optimizeDeps: {
    noDiscovery: true,
    include: [],
  },

  // Path alias: `@/*` -> `src/*` (kept in sync with tsconfig.app.json `paths`).
  resolve: {
    alias: {
      '@': path.resolve(dirname, 'src'),
    },
  },

  server: {
    // Bind on 0.0.0.0 so the Arena live-preview proxy can reach the dev server.
    host: true,
    port: 5173,
    strictPort: false,
    // Vite 6+ blocks unknown Host headers by default; the preview serves the
    // app under a generated `*.e2b.app` hostname, so allow all hosts.
    allowedHosts: true,
    // Same-origin fallback: `/api/**` is forwarded to the Spring Boot backend.
    // The app normally calls `VITE_API_BASE_URL` (absolute) directly, but this
    // proxy removes CORS issues when `VITE_API_BASE_URL=/api/v1` is used.
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },

  preview: {
    host: true,
    port: 5173,
    allowedHosts: true,
  },
})
