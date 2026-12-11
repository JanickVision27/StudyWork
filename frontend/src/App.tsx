import { ToastProvider } from '@/components/common/Toast'
import { AuthProvider } from '@/context/AuthContext'
import AppRoutes from '@/routes/AppRoutes'

/**
 * App shell — providers + route table.
 *
 * Provider order matters:
 *  1. `ToastProvider`  — topmost so `AuthProvider` (and any page) can raise
 *                        toasts, e.g. "Session expired, please log in again".
 *  2. `AuthProvider`   — must sit inside `BrowserRouter` (it calls
 *                        `useNavigate` on logout / 401), which is set up in
 *                        `main.tsx`.
 *  3. `AppRoutes`      — public, protected and role-scoped routes.
 */
export default function App() {
  return (
    <ToastProvider>
      <AuthProvider>
        <AppRoutes />
      </AuthProvider>
    </ToastProvider>
  )
}
