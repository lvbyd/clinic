import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'
import { useUserStore } from '../store/user'
import { usePatientStore } from '../store/patient'
import { usePatientNotificationStore } from '../store/patientNotifications'
import { useStaffBadgesStore } from '../store/staffBadges'
import { LOGOUT_SUCCESS_MESSAGE } from '../utils/authSession'

export function useLogout() {
  const router = useRouter()
  const userStore = useUserStore()
  const patientStore = usePatientStore()
  const patientNotificationStore = usePatientNotificationStore()
  const staffBadges = useStaffBadgesStore()

  return function logout() {
    // store.logout 会先清本地登录态，再用清态前捕获的 token 静默调用退出接口。
    userStore.logout()
    patientStore.reset()
    patientNotificationStore.reset()
    staffBadges.reset()
    ElMessage.closeAll()
    ElMessage.success(LOGOUT_SUCCESS_MESSAGE)
    router.replace('/')
  }
}
