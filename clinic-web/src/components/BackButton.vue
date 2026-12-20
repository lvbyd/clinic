<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const props = defineProps({
  label: {
    type: String,
    default: '返回'
  }
})

const route = useRoute()
const router = useRouter()

const fallbackPath = computed(() => route.meta.parent || '')

function goBack() {
  const returnTo = typeof route.query.from === 'string' ? route.query.from : ''
  if (route.meta.restoreQuery && returnTo
    && (returnTo.startsWith('/clinic/patients/') || returnTo.startsWith('/patient/records'))) {
    router.push(returnTo)
    return
  }
  const historyBack = window.history.state?.back
  if (typeof historyBack === 'string' && historyBack) {
    router.back()
    return
  }
  if (fallbackPath.value) {
    router.push(fallbackPath.value)
    return
  }
  router.push('/')
}
</script>

<template>
  <div class="back-button-row">
    <button type="button" class="back-button" :aria-label="props.label" @click="goBack">
      <span aria-hidden="true">←</span>
      <span>{{ props.label }}</span>
    </button>
  </div>
</template>

<style scoped>
.back-button-row {
  display: flex;
  margin-bottom: 14px;
}

.back-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 38px;
  padding: 0 14px;
  color: #344e4b;
  cursor: pointer;
  background: #fff;
  border: 1px solid #d4dfdc;
  border-radius: 8px;
  font: inherit;
  font-size: 14px;
  transition: color 0.16s ease, border-color 0.16s ease, background-color 0.16s ease;
}

.back-button:hover,
.back-button:focus-visible {
  color: var(--patient-teal, var(--accent));
  background: #f4faf8;
  border-color: var(--patient-teal, var(--accent));
  outline: none;
}

@media (max-width: 720px) {
  .back-button-row {
    margin-bottom: 10px;
  }

  .back-button {
    min-height: 42px;
  }
}
</style>
