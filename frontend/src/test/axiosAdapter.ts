import axios from 'axios'

/**
 * jsdom's `XMLHttpRequest` is not patchable in this environment, so MSW's XHR
 * interceptor never fires (plain `fetch` is intercepted fine). Point Axios at
 * its `fetch` adapter: same HTTP layer, same service code, still fully mocked
 * by MSW.
 *
 * This module is the FIRST import in `src/test/setup.ts` on purpose —
 * `@/services/api` builds its Axios instances at import time and copies
 * `axios.defaults`, so the adapter has to be set before any app module runs.
 */
axios.defaults.adapter = 'fetch'
