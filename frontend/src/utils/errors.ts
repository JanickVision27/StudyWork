import { getErrorMessage, getStatus, isNetworkError } from '@/services/api'

/**
 * Auth-specific error copy (see `docs/api-integration.md` §4 and §7.1).
 *
 * The backend's messages are accurate but technical; the spec asks the UI to
 * show stable, user-facing phrases for the four common auth failures. Anything
 * else falls through to the envelope's own message.
 */

/** Login failures — backend answers 401 `Invalid email or password`. */
export function loginErrorMessage(error: unknown): string {
  if (isNetworkError(error)) return 'Unable to connect to server'
  if (getStatus(error) === 401) return 'Invalid email or password'
  return getErrorMessage(error)
}

/**
 * Registration failures:
 *  - 409 → duplicate email
 *  - 400 + "invitation" in the message → bad teacher invitation code
 *  - offline → connection problem
 */
export function registerErrorMessage(error: unknown): string {
  if (isNetworkError(error)) return 'Unable to connect to server'
  const status = getStatus(error)
  const message = getErrorMessage(error)
  if (status === 409) return 'Email already registered'
  if ((status === 400 || status === 403) && /invitation/i.test(message)) {
    return 'Invalid invitation code'
  }
  // The backend currently reports an invalid teacher code as 400; retain a
  // useful message if a deployment maps the same failure to 403.
  if (status === 403) return 'Teacher registration was forbidden. Check the invitation code.'
  return message
}
