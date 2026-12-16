import React from 'react';

export default function ReminderChoice({value, onChange}) {
  return <label className="flex flex-wrap items-center gap-2 text-sm text-slate-700">
    In-app reminders for all tasks
    <select className="rounded-lg border border-slate-300 bg-white p-2" value={value} onChange={event => onChange(event.target.value)}>
      <option value="NONE">Off</option>
      <option value="SAME_DAY">On the task day</option>
      <option value="DAY_BEFORE">1 day before</option>
    </select>
  </label>
}