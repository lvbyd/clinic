import { defineStore } from 'pinia'
import { experienceApi } from '../api/experience'

const EMPTY_SUMMARY = {
  total: 0,
  visitReminders: 0,
  payment: 0,
  report: 0,
  followUp: 0,
  system: 0
}

export const usePatientNotificationStore = defineStore('patientNotifications', {
  state: () => ({ ...EMPTY_SUMMARY }),
  getters: {
    badgeText: (state) => state.total > 99 ? '99+' : String(state.total)
  },
  actions: {
    sync(summary) {
      if (!summary) return
      Object.assign(this, {
        total: Number(summary.total || 0),
        visitReminders: Number(summary.visitReminders || 0),
        payment: Number(summary.payment || 0),
        report: Number(summary.report || 0),
        followUp: Number(summary.followUp || 0),
        system: Number(summary.system || 0)
      })
    },
    async refresh() {
      const summary = await experienceApi.notificationSummary()
      this.sync(summary)
      return summary
    },
    async markRead(id) {
      const summary = await experienceApi.read(id)
      this.sync(summary)
      return summary
    },
    async markAllRead() {
      const summary = await experienceApi.readAll()
      this.sync(summary)
      return summary
    },
    reset() {
      Object.assign(this, EMPTY_SUMMARY)
    }
  }
})
