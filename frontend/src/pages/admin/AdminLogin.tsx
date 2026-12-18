import Login from '@/pages/auth/Login'

/** Dedicated administrator login; the shared form selects the role-checked API. */
export default function AdminLogin() {
  return <Login adminOnly />
}
