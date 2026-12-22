import request from '../utils/request'
export const paymentApi = {
  byCharge: (chargeId, config = {}) =>
    request.get(`/payment/charge/${chargeId}`, { pageError: true, ...config })
}
