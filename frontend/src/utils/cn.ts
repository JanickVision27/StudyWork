/**
 * Tiny class-name joiner (no dependency).
 *
 * Falsy values (false / null / undefined / '') are skipped so conditional
 * class expressions read naturally:
 *
 *   cn('btn', isLoading && 'opacity-50', className)
 *
 * Assumption (documented): a plain space-join is enough for this codebase —
 * no conflict resolution / tailwind-merge is needed because component
 * variants never emit competing utilities for the same property.
 */
export function cn(...values: Array<string | false | null | undefined>): string {
  return values.filter(Boolean).join(' ')
}
