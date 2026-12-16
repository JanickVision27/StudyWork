import React, { useRef, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { BookOpen, CalendarDays, ClipboardList, HelpCircle, School, Search, Sparkles, X } from 'lucide-react'

const topics = [
  { route: 'assignments', icon: ClipboardList, title: 'Submitting assignments', steps: [
    ['Check the brief', 'Open Assignments and check the deadline and required format.'],
    ['Prepare your answer', 'For TEXT, type in the editor. For FILE_UPLOAD, attach a ZIP under 50 MB. For BOTH, include text and a ZIP.'],
    ['Confirm receipt', 'Submit once, wait for confirmation and check the status and timestamp in My Submissions.'],
  ] },
  { route: 'submissions', icon: BookOpen, title: 'Viewing marks and feedback', steps: [
    ['Find your work', 'Open My Submissions and select the graded assignment.'],
    ['Review your grade', 'Compare your marks with the maximum and read the teacher comments.'],
    ['Explore AI Code Evaluation', 'When available, review the rubric scores and use the feedback to identify what to improve.'],
  ] },
  { route: 'plans', icon: Sparkles, title: 'AI Study Planner', steps: [
    ['Generate a draft', 'Choose a classroom assignment or Custom Subject / Self-Study. Set dates and daily hours, then select Generate.'],
    ['Tweak with AI', 'Try “Limit sessions to 30 minutes, prioritize practice and add a revision day.”'],
    ['Set reminders and approve', 'Use each task’s bell for in-app and email reminders on the task day or one day before. Approve to save your choices.'],
    ['Start a task', 'Expand How to do this task for instructions. You can still change its reminder in the tracker.'],
  ] },
  { route: 'calendar', icon: CalendarDays, title: 'Study Calendar', steps: [
    ['Pick a day', 'Select a date to see deadlines and study sessions.'],
    ['Read the colors', 'Red marks assignment deadlines, blue marks scheduled tasks and green marks completed tasks.'],
    ['Track progress', 'Check off finished tasks in the planner to update your progress bar.'],
  ] },
  { route: 'classrooms', icon: School, title: 'Joining classrooms', steps: [
    ['Get your code', 'Ask your teacher for the 6-character Join Code.'],
    ['Open My Classrooms', 'Select Join Classroom and enter the code.'],
    ['Confirm', 'Join and check that the class appears in your list.'],
  ] },
]

export default function StudentGuideModal() {
  const dialog = useRef(null)
  const search = useRef(null)
  const trigger = useRef(null)
  const { pathname } = useLocation()
  const [query, setQuery] = useState('')
  const [selected, select] = useState(topics[0])
  const matches = topics.filter(({ title, steps }) =>
    [title, ...steps.flat()].join(' ').toLowerCase().includes(query.trim().toLowerCase()))
  const active = matches.includes(selected) ? selected : matches[0]

  function open() {
    const page = pathname.split('/')[2]
    select(topics.find(topic => topic.route === (page === 'tasks' ? 'calendar' : page)) ?? topics[0])
    setQuery('')
    dialog.current.showModal()
    dialog.current.scrollTop = 0
    search.current.focus()
  }

  return <>
    <button ref={trigger} type="button" title="Student Guide & Help" aria-label="Student Guide & Help"
      aria-haspopup="dialog" onClick={open} className="rounded-full p-2 text-slate-600 hover:bg-primary-50 hover:text-primary-700 focus-visible:outline-primary-500">
      <HelpCircle size={20} />
    </button>
    <dialog ref={dialog} aria-labelledby="guide-heading" onClose={() => trigger.current.focus()}
      className="m-auto max-h-[90dvh] w-[94vw] max-w-4xl overflow-y-auto rounded-2xl bg-slate-50 text-left text-sm text-slate-700 shadow-xl backdrop:bg-slate-950/50">
      <div className="sticky top-0 z-10 space-y-4 border-b border-slate-200 bg-white p-4 sm:px-6">
        <div className="flex items-center justify-between gap-2">
          <h2 id="guide-heading" className="text-lg font-bold text-slate-900">Student Guide & Help</h2>
          <button type="button" aria-label="Close guide" className="rounded-lg p-2 hover:bg-slate-100" onClick={() => dialog.current.close()}><X size={20}/></button>
        </div>
        <label className="flex items-center gap-2 rounded-xl border border-slate-200 px-3 focus-within:ring-2 focus-within:ring-primary-500">
          <Search size={17} className="text-slate-400"/>
          <input ref={search} type="search" aria-label="Search guide" placeholder="Search topics or steps…" className="min-w-0 flex-1 py-2.5 outline-none" value={query} onChange={e => setQuery(e.target.value)}/>
        </label>
      </div>
      {active ? <div className="grid gap-5 p-4 sm:grid-cols-[14rem_1fr] sm:p-6">
        <div className="flex flex-wrap content-start gap-1 sm:flex-col">
          {matches.map(topic => <button type="button" key={topic.route} aria-pressed={active === topic} onClick={() => select(topic)}
            className="flex items-center gap-2 rounded-xl p-2 text-left text-xs font-medium transition-colors hover:bg-white aria-pressed:bg-primary-100 aria-pressed:text-primary-800 sm:w-full sm:p-3 sm:text-sm">
            <topic.icon size={17} className="shrink-0"/>{topic.title}
          </button>)}
        </div>
        <section aria-live="polite">
          <h3 className="mb-3 text-lg font-bold text-slate-900">{active.title}</h3>
          <ol className="space-y-3">{active.steps.map(([label, detail], index) =>
            <li key={label} className="flex gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
              <span className="grid h-7 w-7 shrink-0 place-items-center rounded-full bg-primary-600 text-xs font-bold text-white">{index + 1}</span>
              <div><strong className="text-slate-900">{label}</strong><p className="mt-1 font-normal leading-relaxed text-slate-600">{detail}</p></div>
            </li>)}
          </ol>
        </section>
      </div> : <p role="status" className="p-6">No matching steps. Try “ZIP” or “marks”.</p>}
    </dialog>
  </>
}
