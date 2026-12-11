import { setupServer } from 'msw/node'
import { handlers } from './handlers'

/**
 * MSW server — intercepts Axios' XHR calls during `vitest run`.
 * `setup.ts` calls `server.resetHandlers()` before every test so overrides
 * applied with `server.use(...)` never leak into the next case.
 */
export const server = setupServer(...handlers)
