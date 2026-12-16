import React from 'react'
import { Bell, BellOff, LoaderCircle } from 'lucide-react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { studyTaskService } from '@/services/studyTaskService'

export default function ReminderChoice({ title, value, onChange, disabled = false, saving = false }) {
  const enabled = value && value !== 'NONE'
  const Icon = saving ? LoaderCircle : enabled ? Bell : BellOff
  return <label title="In-app and email reminder" className={`inline-flex max-w-full items-center gap-1 rounded-lg border px-2 text-xs font-medium focus-within:ring-2 focus-within:ring-primary-500 ${enabled ? 'border-primary-200 bg-primary-50 text-primary-800' : 'border-slate-200 bg-white text-slate-600 hover:border-primary-300'}`}>
    <Icon aria-hidden="true" size={14} className={saving ? 'animate-spin' : ''}/>
    <select aria-label={`Reminder for ${title}`} className="min-w-0 cursor-pointer bg-transparent py-2 outline-none disabled:opacity-60"
      disabled={disabled || saving} value={value ?? 'NONE'} onChange={event => onChange(event.target.value)}>
      <option value="NONE">Off</option>
      <option value="SAME_DAY">On the task day</option>
      <option value="DAY_BEFORE">1 day before</option>
    </select>
  </label>
}

export function SavedReminder({ item }) {
  const client = useQueryClient()
  const save = useMutation({
    mutationFn: reminderType => studyTaskService.update(item.taskId, { reminderType }),
    onSuccess: async updated => {
      client.setQueryData(['ai', 'study-plans'], plans => plans?.map(plan => ({
        ...plan, items: plan.items.map(task => task.taskId === item.taskId
          ? { ...task, reminderType: updated.reminderType } : task),
      })))
      await client.invalidateQueries({ queryKey: ['study-tasks'] })
    },
  })
  return <div className="mt-2 flex flex-wrap items-center gap-2 text-xs">
    <ReminderChoice title={item.taskTitle} value={save.isPending ? save.variables : item.reminderType}
      onChange={save.mutate} saving={save.isPending}/>
    <span role="status" className="text-slate-500">{save.isPending ? 'Saving…' : save.isSuccess ? 'Saved' : ''}</span>
    {save.isError && <span role="alert" className="text-danger-700">Reminder not saved. Try again.</span>}
  </div>
}
