import type { ReactNode } from 'react'
import { GraduationCap, ShieldCheck, Sparkles, Users } from 'lucide-react'
import { Link } from 'react-router-dom'
import useDocumentTitle from '@/hooks/useDocumentTitle'

/**
 * Public landing page (no auth required).
 *
 * Shows the product identity, login/register entry points, and a visible
 * administrator portal link. Role-aware redirects live in `AppRoutes.tsx`.
 */
export default function Home() {
  useDocumentTitle('AI-powered assignments')
  return (
    <div className="flex min-h-screen flex-col bg-surface">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center justify-between px-4 sm:px-6">
          <div className="flex items-center gap-2">
            <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-primary-600 text-white">
              <GraduationCap className="h-5 w-5" aria-hidden="true" />
            </span>
            <span className="text-lg font-semibold tracking-tight text-slate-900">
              StudyWork
            </span>
          </div>
          <nav aria-label="Account access" className="flex items-center gap-2 sm:gap-3">
            <Link
              to="/admin/login"
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 px-3 py-2 text-sm font-medium text-slate-700 hover:border-primary-300 hover:bg-primary-50 hover:text-primary-700"
            >
              <ShieldCheck className="h-4 w-4" aria-hidden="true" />
              Admin portal
            </Link>
            <Link
              to="/login"
              className="rounded-lg px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 hover:text-slate-900"
            >
              Log in
            </Link>
            <Link
              to="/register"
              className="rounded-lg bg-primary-600 px-4 py-2 text-sm font-medium text-white shadow-sm hover:bg-primary-700"
            >
              Get started
            </Link>
          </nav>
        </div>
      </header>

      <main className="mx-auto flex w-full max-w-6xl flex-1 flex-col items-center justify-center px-4 py-16 text-center sm:px-6">
        <span className="inline-flex items-center gap-2 rounded-full border border-primary-200 bg-primary-50 px-3 py-1 text-xs font-medium text-primary-700">
          <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
          AI-powered assignments, study tasks and plans
        </span>

        <h1 className="mt-6 max-w-3xl text-4xl font-bold tracking-tight text-slate-900 sm:text-5xl">
          The assignment platform for students and teachers
        </h1>

        <p className="mt-4 max-w-2xl text-base leading-7 text-slate-500">
          Create classrooms, publish assignments, collect submissions, grade
          with feedback, and let AI explain work, break it into tasks and build
          your study plan.
        </p>

        <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
          <Link
            to="/register"
            className="rounded-xl bg-primary-600 px-6 py-3 text-sm font-semibold text-white shadow-sm hover:bg-primary-700"
          >
            Create an account
          </Link>
          <Link
            to="/login"
            className="rounded-xl border border-slate-300 bg-white px-6 py-3 text-sm font-semibold text-slate-700 shadow-sm hover:bg-slate-50"
          >
            Log in
          </Link>
          <Link
            to="/admin/login"
            className="inline-flex items-center gap-2 rounded-xl border border-primary-200 bg-primary-50 px-6 py-3 text-sm font-semibold text-primary-700 shadow-sm hover:bg-primary-100"
          >
            <ShieldCheck className="h-4 w-4" aria-hidden="true" />
            Admin portal
          </Link>
        </div>

        <div className="mt-14 grid w-full max-w-4xl gap-4 sm:grid-cols-2">
          <FeatureCard
            icon={<GraduationCap className="h-5 w-5" aria-hidden="true" />}
            title="For students"
            description="Join classrooms with a code, submit and resubmit work, track grades, keep personal study tasks and get AI help."
          />
          <FeatureCard
            icon={<Users className="h-5 w-5" aria-hidden="true" />}
            title="For teachers"
            description="Create classrooms and assignments, publish drafts, review every submission and grade with feedback."
          />
        </div>
      </main>

      <footer className="border-t border-slate-200 bg-white">
        <div className="mx-auto w-full max-w-6xl px-4 py-6 text-center text-sm text-slate-500 sm:px-6">
          StudyWork — student &amp; teacher assignment management
        </div>
      </footer>
    </div>
  )
}

function FeatureCard({
  icon,
  title,
  description,
}: {
  icon: ReactNode
  title: string
  description: string
}) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-5 text-left shadow-card">
      <span className="flex h-10 w-10 items-center justify-center rounded-lg bg-primary-50 text-primary-600">
        {icon}
      </span>
      <h2 className="mt-3 text-base font-semibold text-slate-900">{title}</h2>
      <p className="mt-1 text-sm leading-6 text-slate-500">{description}</p>
    </div>
  )
}
