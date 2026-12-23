import { defineStore } from 'pinia'
import { experienceApi } from '../api/experience'
import { patientApi } from '../api/patient'

const PATIENT_KEY = 'clinic_selected_patient'

export const usePatientStore = defineStore('patient', {
  state: () => ({
    family: [],
    selectedPatientId: Number(localStorage.getItem(PATIENT_KEY)) || null,
    loaded: false,
    summary: null,
    summaryLoaded: false,
    summaryLoading: false,
    summaryRequestId: 0,
    summaryError: ''
  }),
  getters: {
    selected: (state) => state.family.find((item) => Number(item.patientId) === state.selectedPatientId)
      || state.family.find((item) => item.isDefault)
      || state.family[0],
    selectedLabel() {
      const patient = this.selected
      return patient ? `${patient.name}（${patient.relation}）` : '选择就诊人'
    }
  },
  actions: {
    async load(config = {}) {
      this.family = await experienceApi.family(config)
      const stillBound = this.family.some((item) => Number(item.patientId) === this.selectedPatientId)
      if (!stillBound) {
        const fallback = this.family.find((item) => item.isDefault) || this.family[0]
        this.select(fallback?.patientId)
      }
      this.loaded = true
    },
    async loadSummary({ force = false, silent = false } = {}) {
      if (this.summaryLoaded && !force) return this.summary
      const requestId = ++this.summaryRequestId
      if (!silent) {
        this.summaryLoading = true
        this.summaryError = ''
      }
      try {
        const result = await patientApi.summary({ silent })
        if (requestId !== this.summaryRequestId) return this.summary
        if (!result || typeof result !== 'object' || !('pendingChargeCount' in result)) {
          throw new Error('摘要数据为空')
        }
        this.summary = result
        this.summaryLoaded = true
        this.summaryError = ''
        return result
      } catch (error) {
        if (requestId !== this.summaryRequestId) return this.summary
        if (!silent) {
          this.summary = null
          this.summaryError = '暂时无法读取待办摘要，请重试。'
        }
        throw error
      } finally {
        if (requestId === this.summaryRequestId) this.summaryLoading = false
      }
    },
    select(patientId) {
      this.summaryRequestId += 1
      this.selectedPatientId = Number(patientId) || null
      this.summary = null
      this.summaryLoaded = false
      this.summaryLoading = false
      this.summaryError = ''
      if (this.selectedPatientId) {
        localStorage.setItem(PATIENT_KEY, String(this.selectedPatientId))
      } else {
        localStorage.removeItem(PATIENT_KEY)
      }
    },
    reset() {
      this.summaryRequestId += 1
      this.family = []
      this.selectedPatientId = null
      this.loaded = false
      this.summary = null
      this.summaryLoaded = false
      this.summaryLoading = false
      this.summaryError = ''
      localStorage.removeItem(PATIENT_KEY)
    }
  }
})
