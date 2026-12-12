import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarDays, ChevronLeft, ChevronRight, CheckCircle2, Circle } from 'lucide-react'
import Button from '@/components/common/Button'
import ErrorMessage from '@/components/common/ErrorMessage'
import { useToast } from '@/components/common/Toast'
import useDocumentTitle from '@/hooks/useDocumentTitle'
import { getErrorMessage } from '@/services/api'
import { plannerService } from '@/services/plannerService'
import type { CalendarEvent } from '@/types/planner'

const pad = (n: number) => String(n).padStart(2, '0')
const iso = (date: Date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`

export default function StudyCalendar() {
  useDocumentTitle('Study Calendar')
  const [anchor, setAnchor] = useState(() => new Date())
  const [viewMode, setViewMode] = useState<'month' | 'week'>('month')
  const [selected, setSelected] = useState<CalendarEvent | null>(null)
  const queryClient = useQueryClient()
  const toast = useToast()
  const days = useMemo(() => {
    const first = viewMode === 'month' ? new Date(anchor.getFullYear(), anchor.getMonth(), 1) : new Date(anchor)
    const start = new Date(first)
    start.setDate(first.getDate() - first.getDay())
    return Array.from({ length: viewMode === 'month' ? 42 : 7 }, (_, index) => {
      const date = new Date(start)
      date.setDate(start.getDate() + index)
      return date
    })
  }, [anchor, viewMode])
  const queryRange = { start: iso(days[0]), end: iso(days[days.length - 1]) }
  const eventsQuery = useQuery({
    queryKey: ['calendar', queryRange.start, queryRange.end],
    queryFn: () => plannerService.events(queryRange.start, queryRange.end),
  })
  const toggle = useMutation({
    mutationFn: (event: CalendarEvent) => plannerService.toggleComplete(event.id),
    onMutate: async (event) => {
      await queryClient.cancelQueries({ queryKey: ['calendar'] })
      setSelected((current) => current?.id === event.id ? { ...current, isCompleted: !event.isCompleted } : current)
      const snapshots = queryClient.getQueriesData<CalendarEvent[]>({ queryKey: ['calendar'] })
      snapshots.forEach(([key, value]) => {
        if (value) queryClient.setQueryData(key, value.map((item) => item.id === event.id ? { ...item, isCompleted: !item.isCompleted } : item))
      })
      return { snapshots }
    },
    onError: (error, event, context) => {
      context?.snapshots.forEach(([key, value]) => queryClient.setQueryData(key, value))
      setSelected((current) => current?.id === event.id ? { ...current, isCompleted: event.isCompleted } : current)
      toast.error(getErrorMessage(error))
    },
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: ['calendar'] })
      queryClient.invalidateQueries({ queryKey: ['study-tasks'] })
      queryClient.invalidateQueries({ queryKey: ['dashboard'] })
    },
  })
  const events = eventsQuery.data ?? []
  const grouped = useMemo(() => {
    const map = new Map<string, CalendarEvent[]>()
    events.forEach((event) => map.set(event.date, [...(map.get(event.date) ?? []), event]))
    return map
  }, [events])

  return <div className="space-y-6">
    <header className="flex flex-wrap items-center justify-between gap-4">
      <div><h1 className="text-2xl font-bold text-slate-900">Study Calendar</h1><p className="mt-1 text-sm text-slate-500">Assignment deadlines and scheduled study sessions.</p></div>
      <div className="flex flex-wrap items-center gap-2"><div className="mr-2 inline-flex rounded-lg border border-slate-200 p-1"><button onClick={() => setViewMode('month')} className={`rounded px-2 py-1 text-xs ${viewMode === 'month' ? 'bg-primary-50 font-semibold text-primary-700' : 'text-slate-500'}`}>Month</button><button onClick={() => setViewMode('week')} className={`rounded px-2 py-1 text-xs ${viewMode === 'week' ? 'bg-primary-50 font-semibold text-primary-700' : 'text-slate-500'}`}>Week</button></div><Button variant="secondary" onClick={() => setAnchor(new Date())}>Today</Button><Button variant="ghost" aria-label="Previous period" onClick={() => setAnchor((date) => { const next = new Date(date); viewMode === 'month' ? next.setMonth(next.getMonth() - 1) : next.setDate(next.getDate() - 7); return next })}><ChevronLeft /></Button><h2 className="min-w-36 text-center font-semibold">{anchor.toLocaleDateString(undefined, { month: 'long', year: 'numeric' })}</h2><Button variant="ghost" aria-label="Next period" onClick={() => setAnchor((date) => { const next = new Date(date); viewMode === 'month' ? next.setMonth(next.getMonth() + 1) : next.setDate(next.getDate() + 7); return next })}><ChevronRight /></Button></div>
    </header>
    <div className="flex gap-4 text-xs text-slate-600"><span className="text-danger-600">● Assignment deadline</span><span className="text-primary-600">● Study task</span><span className="text-emerald-600">● Completed</span></div>
    {eventsQuery.error ? <ErrorMessage message={getErrorMessage(eventsQuery.error)} /> : null}
    <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-card">
      <div className="grid grid-cols-7 border-b bg-slate-50">{['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map((day) => <div key={day} className="p-2 text-center text-xs font-semibold text-slate-500">{day}</div>)}</div>
      <div className="grid grid-cols-7">
        {days.map((date) => {
          const dateKey = iso(date)
          const dayEvents = grouped.get(dateKey) ?? []
          return <div key={dateKey} className={`min-h-28 border-b border-r p-1.5 ${viewMode === 'week' || date.getMonth() === anchor.getMonth() ? '' : 'bg-slate-50/70 text-slate-400'}`}>
            <span className={`mb-1 inline-flex h-6 w-6 items-center justify-center rounded-full text-xs ${dateKey === iso(new Date()) ? 'bg-primary-600 font-bold text-white' : ''}`}>{date.getDate()}</span>
            <div className="space-y-1">{dayEvents.slice(0, 3).map((event) => { const duration = event.durationMinutes ? `${event.durationMinutes >= 60 ? `${(event.durationMinutes / 60).toFixed(1).replace(/\.0$/, '')}h` : `${event.durationMinutes}m`}: ` : ''; return <button key={`${event.type}-${event.id}`} onClick={() => setSelected(event)} className={`block w-full truncate rounded px-1.5 py-1 text-left text-[11px] ${event.type === 'ASSIGNMENT' ? 'bg-orange-50 text-orange-800' : event.isCompleted ? 'bg-emerald-50 text-emerald-800 line-through' : 'bg-indigo-50 text-indigo-800'}`} title={event.title}>{event.type === 'ASSIGNMENT' ? '📌 ' : event.isCompleted ? '✓ ' : '📘 '}{duration}{event.title}</button>})}{dayEvents.length > 3 ? <span className="pl-1 text-[10px] text-slate-500">+{dayEvents.length - 3} more</span> : null}</div>
          </div>
        })}
      </div>
    </div>
    {selected ? <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-card"><div className="flex items-start justify-between gap-4"><div><p className="text-xs font-semibold uppercase tracking-wide text-slate-500">{selected.type === 'STUDY_TASK' ? 'Study task' : 'Assignment deadline'}</p><h3 className={`mt-1 text-lg font-semibold ${selected.isCompleted ? 'text-emerald-700 line-through' : 'text-slate-900'}`}>{selected.title}</h3><p className="mt-1 text-sm text-slate-500">{selected.date}{selected.classroomName ? ` · ${selected.classroomName}` : ''}{selected.durationMinutes ? ` · ${selected.durationMinutes} min` : ''}{selected.maxScore ? ` · ${selected.maxScore} marks` : ''}</p>{selected.priority ? <p className="mt-2 text-xs font-medium text-slate-600">Priority: {selected.priority}</p> : null}</div><button aria-label="Close event details" onClick={() => setSelected(null)} className="text-slate-400 hover:text-slate-700">×</button></div>{selected.type === 'STUDY_TASK' ? <Button className="mt-4" variant={selected.isCompleted ? 'secondary' : 'primary'} loading={toggle.isPending} leftIcon={selected.isCompleted ? <Circle className="h-4 w-4" /> : <CheckCircle2 className="h-4 w-4" />} onClick={() => toggle.mutate(selected)}>{selected.isCompleted ? 'Mark as pending' : 'Mark as completed'}</Button> : null}</section> : null}
    {!eventsQuery.isLoading && !events.length ? <div className="flex items-center gap-2 text-sm text-slate-500"><CalendarDays className="h-4 w-4" />No events in this period.</div> : null}
  </div>
}
