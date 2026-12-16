import React, { useRef, useState } from 'react'
import { HelpCircle, X } from 'lucide-react'

const topics = [
  ['📝 Submitting Assignments', 'Submit',
    'Open Assignments, choose your assignment and check the deadline and submission format.',
    'TEXT: type your answer in the editor. FILE_UPLOAD: select a ZIP under 50 MB. For BOTH, enter your text and attach the ZIP.',
    'Submit once and wait for confirmation. Open My Submissions and check the status and timestamp as your receipt.'],
  ['📊 Viewing Marks & AI Evaluation', 'My Submissions',
    'Open My Submissions and select the assignment after your teacher grades it.',
    'Check your marks and read the teacher comments for changes to make.',
    'When available, open AI Code Evaluation and compare each rubric score with its feedback.'],
  ['🧠 AI Study Planner', '✨ Generate',
    'Select a classroom assignment or choose Custom Subject / Self-Study and enter your topic. Set your dates and daily hours, then Generate.',
    'Use Tweak with AI to request changes like “Limit sessions to 30 minutes, prioritize practice and add a revision day.”',
    'Review the draft, choose optional reminders and approve. Expand 📖 How to do this task for detailed instructions.'],
  ['📅 Study Calendar & Task Tracking', 'Study Calendar',
    'Choose a date to see deadlines and study sessions.',
    '🔴 Red: assignment deadlines. 🔵 Blue: scheduled study tasks. 🟢 Green: completed tasks.',
    'Check off finished tasks in the planner. The progress bar shows the share of tasks you have completed.'],
  ['🏫 Joining Classrooms', 'Join Classroom',
    'Ask your teacher for the 6-character Join Code.',
    'Go to My Classrooms and select Join Classroom.',
    'Enter the code, confirm and check your classroom list.'],
]

export default function StudentGuideModal({ compact = false, collapsed = false }) {
  const dialog = useRef(null)
  const [query, search] = useState('')
  const [selected, select] = useState(topics[0])
  const matches = topics.filter(topic => topic.join(' ').toLowerCase().includes(query.trim().toLowerCase()))
  const active = matches.includes(selected) ? selected : matches[0]
  return <>
    <button type="button" title="Student Guide & Help" aria-label="Student Guide & Help" onClick={() => dialog.current.showModal()}
      className="flex items-center gap-3 rounded-lg p-2 text-sm font-medium text-slate-600 hover:bg-indigo-50">
      <HelpCircle size={20}/>{!compact && <span className={collapsed ? "hidden lg:block" : ""}>Student Guide & Help</span>}
    </button>
    <dialog ref={dialog} aria-label="Student Guide & Help" className="m-auto max-h-[90dvh] w-[94vw] max-w-3xl rounded-2xl bg-white p-5 text-left text-sm text-slate-700 shadow-xl backdrop:bg-slate-900/50">
      <div className="flex items-center justify-between">
        <h2 className="text-xl font-bold">Student Guide & Help</h2>
        <button type="button" aria-label="Close guide" onClick={() => dialog.current.close()}><X/></button>
      </div>
      <input type="search" aria-label="Search guide" placeholder="Search topics or steps…" className="my-4 w-full rounded-xl border border-slate-200 p-3" value={query} onChange={e => search(e.target.value)}/>
      {active ? <div className="grid gap-4 sm:grid-cols-[14rem_1fr]">
        <div className="flex gap-1 overflow-x-auto sm:flex-col">
          {matches.map(topic => <button type="button" key={topic[0]} aria-pressed={active === topic} onClick={() => select(topic)}
            className="shrink-0 rounded-xl p-3 text-left transition-colors hover:bg-slate-100 aria-pressed:bg-indigo-100 aria-pressed:text-indigo-900">{topic[0]}</button>)}
        </div>
        <section aria-live="polite" className="space-y-3 rounded-xl bg-slate-50 p-4">
          <h3 className="font-bold">{active[0]}</h3>
          <span className="inline-block rounded-full bg-indigo-100 px-3 py-1 text-xs text-indigo-800">Look for {active[1]}</span>
          {active.slice(2).map((step,i) => <p key={step} className="rounded-lg bg-white p-3 leading-relaxed shadow-sm"><strong className="block text-xs text-indigo-600">Step {i+1}</strong>{step}</p>)}
        </section>
      </div> : <p>No matching steps. Try “ZIP” or “grades”.</p>}
    </dialog>
  </>
}
