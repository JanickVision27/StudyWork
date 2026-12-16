// AI output must never opt a student in. Draft tasks have no IDs yet, so
// match unchanged titles within a day, consuming each occurrence only once.
/**
 * @param {import("../../types/planner").PlannerDraft} next
 * @param {import("../../types/planner").PlannerDraft | null} [previous]
 * @returns {import("../../types/planner").PlannerDraft}
 */
export function withDraftReminders(next, previous = null) {
  const choices = new Map()
  const key = (day, task) => `${day.date}:${task.title.trim().toLowerCase()}`
  for (const day of previous?.days ?? []) {
    for (const task of day.tasks) {
      const id = key(day, task)
      if (!choices.has(id)) choices.set(id, [])
      choices.get(id).push(task.reminderType ?? 'NONE')
    }
  }
  return {
    ...next,
    days: next.days.map(day => ({
      ...day,
      tasks: day.tasks.map(task => ({
        ...task,
        reminderType: choices.get(key(day, task))?.shift() ?? 'NONE',
      })),
    })),
  }
}
