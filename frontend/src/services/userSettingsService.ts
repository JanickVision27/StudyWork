import { api } from './api'

export const userSettingsService = {
  async uploadAvatar(file: File): Promise<string> {
    const form = new FormData()
    form.append('file', file)
    const { data } = await api.post<{ avatarUrl: string }>('/users/profile/avatar', form)
    return data.avatarUrl
  },
  async removeAvatar(): Promise<void> {
    await api.delete('/users/profile/avatar')
  },
  async getReminderPreference(): Promise<number> {
    const { data } = await api.get<{ daysBefore: number }>('/users/reminder-preference')
    return data.daysBefore
  },
  async setReminderPreference(daysBefore: number): Promise<number> {
    const { data } = await api.put<{ daysBefore: number }>('/users/reminder-preference', { daysBefore })
    return data.daysBefore
  },
}
