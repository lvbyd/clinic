import request from '../utils/request'
export const paymentApi = { byCharge: (chargeId) => request.get(`/payment/charge/${chargeId}`) }
