import request from '../utils/request'

export const dashboardApi = {
  card: (key, config = {}) => request.get(`/dashboard/cards/${key}`, config),
  items: (key, config = {}) =>
    request.get(`/dashboard/cards/${key}/items`, { pageError: true, ...config })
}
