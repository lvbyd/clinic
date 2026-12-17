import { defineStore } from 'pinia'
import { experienceApi } from '../api/experience'

const PATIENT_KEY = 'clinic_selected_patient'

export const usePatientStore = defineStore('patient', {
  state: () => ({
    family: [],
    selectedPatientId: Number(localStorage.getItem(PATIENT_KEY)) || null,
    loaded: false
  }),
  getters: {
    selected: (state) => state.family.find((item) => item.patientId === state.selectedPatientId)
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
      const stillBound = this.family.some((item) => item.patientId === this.selectedPatientId)
      if (!stillBound) {
        const fallback = this.family.find((item) => item.isDefault) || this.family[0]
        this.select(fallback?.patientId)
      }
      this.loaded = true
    },
    select(patientId) {
      this.selectedPatientId = Number(patientId) || null
      if (this.selectedPatientId) {
        localStorage.setItem(PATIENT_KEY, String(this.selectedPatientId))
      } else {
        localStorage.removeItem(PATIENT_KEY)
      }
    },
    reset() {
      this.family = []
      this.selectedPatientId = null
      this.loaded = false
      localStorage.removeItem(PATIENT_KEY)
    }
  }
})
