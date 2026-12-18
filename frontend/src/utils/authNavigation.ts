/** Return the dedicated login screen for the area that lost authentication. */
export function loginPathFor(pathname: string): string {
  return pathname === '/admin' || pathname.startsWith('/admin/')
    ? '/admin/login'
    : '/login'
}
