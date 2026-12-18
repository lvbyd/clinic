<script setup>
import emptyIllustration from '../assets/illustrations/empty-state.webp'

defineProps({
  title: { type: String, default: '暂无内容' },
  description: { type: String, default: '' },
  compact: { type: Boolean, default: false }
})
</script>

<template>
  <div class="app-empty" :class="{ compact }">
    <img :src="emptyIllustration" alt="暂无内容插画" loading="lazy" decoding="async" />
    <strong>{{ title }}</strong>
    <p v-if="description">{{ description }}</p>
    <div v-if="$slots.default" class="empty-actions"><slot /></div>
  </div>
</template>

<style scoped>
.app-empty {
  display: flex;
  align-items: center;
  flex-direction: column;
  justify-content: center;
  padding: 28px 18px;
  color: var(--ink-secondary);
  text-align: center;
}

.app-empty img {
  display: block;
  width: min(190px, 58vw);
  height: auto;
  margin-bottom: 10px;
  object-fit: contain;
}

.app-empty strong {
  color: var(--ink-primary);
  font-size: 16px;
}

.app-empty p {
  max-width: 420px;
  margin: 7px 0 0;
  line-height: 1.65;
}

.empty-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  margin-top: 14px;
}

.app-empty.compact {
  padding: 12px;
}

.app-empty.compact img {
  width: 86px;
  margin-bottom: 5px;
}

.app-empty.compact strong {
  font-size: 14px;
}

.app-empty.compact p {
  margin-top: 4px;
  font-size: 13px;
}
</style>
