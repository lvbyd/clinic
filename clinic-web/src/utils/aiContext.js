export function resolvePatientId(value = globalThis.localStorage?.getItem('clinic_selected_patient')) {
  const id = Number(value)
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

export function aiChatPath(patientId) {
  const id = resolvePatientId(patientId)
  return `/api/ai/chat${id ? `?patientId=${id}` : ''}`
}
