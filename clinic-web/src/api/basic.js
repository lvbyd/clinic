import request from '../utils/request'

function crud(base) {
  return {
    page: (params, config = {}) => request.get(`${base}/page`, { params, pageError: true, ...config }),
    get: (id) => request.get(`${base}/${id}`),
    create: (data) => request.post(base, data),
    update: (id, data) => request.put(`${base}/${id}`, data),
    remove: (id) => request.delete(`${base}/${id}`)
  }
}

export const departmentApi = {
  ...crud('/basic/department'),
  options: () => request.get('/basic/department/options')
}

export const employeeApi = crud('/basic/employee')

export const patientApi = crud('/basic/patient')

export const medicineApi = {
  ...crud('/basic/medicine'),
  options: () => request.get('/basic/medicine/options'),
  types: () => request.get('/basic/medicine/types')
}
