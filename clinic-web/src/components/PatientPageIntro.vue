<script setup>
defineProps({
  eyebrow: {
    type: String,
    default: '患者服务'
  },
  title: {
    type: String,
    required: true
  },
  description: {
    type: String,
    default: ''
  }
})
</script>

<template>
  <header class="patient-page-intro">
    <div>
      <span v-if="eyebrow" class="eyebrow">{{ eyebrow }}</span>
      <h1>{{ title }}</h1>
      <p v-if="description">{{ description }}</p>
    </div>
    <div v-if="$slots.default" class="intro-actions">
      <slot />
    </div>
  </header>
</template>

<style scoped>
.patient-page-intro {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 16px;
  padding: 4px 2px 0;
}

.eyebrow {
  display: block;
  margin-bottom: 6px;
  color: var(--accent);
  font-size: 12px;
  font-weight: 750;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

h1 {
  margin: 0;
  color: var(--patient-ink);
  font-family: var(--patient-title-font);
  font-size: clamp(20px, 2.2vw, 24px);
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.25;
}

p {
  max-width: 680px;
  display: -webkit-box;
  margin: 7px 0 0;
  overflow: hidden;
  color: var(--patient-muted);
  font-size: 14px;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.intro-actions {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: 10px;
}

@media (max-width: 720px) {
  .patient-page-intro {
    align-items: flex-start;
    flex-direction: column;
  gap: 12px;
  margin-bottom: 12px;
  }

  .intro-actions {
    width: 100%;
  }

  .intro-actions :deep(.el-button) {
    min-height: 44px;
  }
}
</style>
