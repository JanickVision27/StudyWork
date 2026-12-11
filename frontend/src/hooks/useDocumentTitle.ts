import { useEffect } from 'react'

const TITLE_SUFFIX = 'StudyWork'

/**
 * Sets `document.title` for the lifetime of the calling component.
 *
 * Usage:
 *   useDocumentTitle('Log in')   // → "Log in · StudyWork"
 *
 * Restores the previous title on unmount so route changes never leak a stale
 * value. Passing an empty string sets the bare brand name.
 */
export function useDocumentTitle(title: string): void {
  useEffect(() => {
    const previous = document.title
    document.title = title ? `${title} · ${TITLE_SUFFIX}` : TITLE_SUFFIX
    return () => {
      document.title = previous
    }
  }, [title])
}

export default useDocumentTitle
