import path from 'node:path'
import { fileURLToPath } from 'node:url'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

const dirname = path.dirname(fileURLToPath(import.meta.url))

/**
 * Vitest config (Step 19).
 *
 * Kept separate from `vite.config.ts` so the dev/preview server config stays
 * untouched: the test run does not need the Tailwind plugin or the backend
 * proxy, only the `@/` alias, jsdom and the jest-dom matchers.
 */
export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: {
      '@': path.resolve(dirname, 'src'),
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'],
    css: false,
    restoreMocks: true,
    clearMocks: true,
    // Every request is intercepted by MSW; anything unmatched should fail
    // loudly instead of silently hitting the network.
    server: {
      deps: {
        inline: [/msw/],
      },
    },
  },
})
