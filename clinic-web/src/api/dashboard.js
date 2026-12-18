import request from '../utils/request'

export const dashboardApi = {
  card: (key) => request.get(`/dashboard/cards/${key}`, { silent: true }),
  items: (key, config = {}) => request.get(`/dashboard/cards/${key}/items`, config)
}
