import { useUserStore } from '../store/user'

export default {
  mounted(el, binding) {
    const store = useUserStore()
    const code = binding.value
    if (code && !store.permissions.includes(code)) {
      el.parentNode && el.parentNode.removeChild(el)
    }
  }
}
