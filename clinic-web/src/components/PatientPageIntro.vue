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
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 20px;
  padding: 4px 2px 0;
}

h1 {
  margin: 0;
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: clamp(28px, 3.2vw, 42px);
  font-weight: 650;
  letter-spacing: -0.035em;
  line-height: 1.14;
}

p {
  max-width: 680px;
  margin: 10px 0 0;
  color: var(--patient-muted);
  font-size: 15px;
  line-height: 1.75;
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
    gap: 14px;
    margin-bottom: 16px;
  }

  .intro-actions {
    width: 100%;
  }
}
</style>
