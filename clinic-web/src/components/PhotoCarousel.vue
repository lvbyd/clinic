<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  slides: {
    type: Array,
    required: true
  },
  interval: {
    type: Number,
    default: 5200
  },
  label: {
    type: String,
    default: '图片轮播'
  }
})

const current = ref(0)
const interactionPaused = ref(false)
const manualPaused = ref(false)
const documentHidden = ref(false)
const reducedMotion = ref(false)
let timer = null
let touchStartX = 0
let motionQuery = null

const slideCount = computed(() => props.slides.length || 0)
const isPaused = computed(
  () =>
    manualPaused.value ||
    interactionPaused.value ||
    documentHidden.value ||
    reducedMotion.value
)

function clearTimer() {
  if (timer) {
    window.clearTimeout(timer)
    timer = null
  }
}

function scheduleNext() {
  clearTimer()
  if (slideCount.value < 2 || isPaused.value) {
    return
  }
  timer = window.setTimeout(() => {
    current.value = (current.value + 1) % slideCount.value
    scheduleNext()
  }, props.interval)
}

function goTo(index) {
  if (slideCount.value < 2) {
    return
  }
  current.value = (index + slideCount.value) % slideCount.value
  scheduleNext()
}

function previous() {
  goTo(current.value - 1)
}

function next() {
  goTo(current.value + 1)
}

function togglePlayback() {
  manualPaused.value = !manualPaused.value
  scheduleNext()
}

function handleFocusOut(event) {
  if (!event.currentTarget.contains(event.relatedTarget)) {
    interactionPaused.value = false
  }
}

function handleVisibility() {
  documentHidden.value = document.hidden
  scheduleNext()
}

function handleMotionChange(event) {
  reducedMotion.value = event.matches
  scheduleNext()
}

function handleTouchStart(event) {
  touchStartX = event.changedTouches[0]?.clientX || 0
}

function handleTouchEnd(event) {
  const endX = event.changedTouches[0]?.clientX || 0
  const distance = endX - touchStartX
  if (Math.abs(distance) < 42) {
    return
  }
  distance > 0 ? previous() : next()
}

watch(
  () => props.slides.length,
  () => {
    current.value = 0
    scheduleNext()
  }
)

watch(isPaused, scheduleNext)

onMounted(() => {
  motionQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
  reducedMotion.value = motionQuery.matches
  motionQuery.addEventListener('change', handleMotionChange)
  document.addEventListener('visibilitychange', handleVisibility)
  documentHidden.value = document.hidden
  scheduleNext()
})

onBeforeUnmount(() => {
  clearTimer()
  motionQuery?.removeEventListener('change', handleMotionChange)
  document.removeEventListener('visibilitychange', handleVisibility)
})
</script>

<template>
  <section
    class="photo-carousel"
    role="region"
    aria-roledescription="轮播图"
    :aria-label="label"
    @mouseenter="interactionPaused = true"
    @mouseleave="interactionPaused = false"
    @focusin="interactionPaused = true"
    @focusout="handleFocusOut"
    @touchstart.passive="handleTouchStart"
    @touchend.passive="handleTouchEnd"
  >
    <div class="carousel-viewport">
      <div
        class="carousel-track"
        :style="{ transform: `translateX(-${current * 100}%)` }"
      >
        <figure
          v-for="(slide, index) in slides"
          :key="slide.src"
          class="carousel-slide"
          :class="{ 'is-active': current === index }"
          :aria-hidden="current !== index"
        >
          <img
            :src="slide.src"
            :alt="slide.alt"
            :loading="index === 0 ? 'eager' : 'lazy'"
            :fetchpriority="index === 0 ? 'high' : 'auto'"
            decoding="async"
            draggable="false"
            :style="{ objectPosition: slide.position || 'center' }"
          />
        </figure>
      </div>
    </div>

    <template v-if="slideCount > 1">
      <div class="carousel-meta">
        <span class="carousel-count">
          <strong>{{ String(current + 1).padStart(2, '0') }}</strong>
          <i>/</i>
          {{ String(slideCount).padStart(2, '0') }}
        </span>
        <div class="carousel-dots" role="tablist" aria-label="选择轮播图片">
          <button
            v-for="(slide, index) in slides"
            :key="slide.src"
            type="button"
            role="tab"
            :aria-selected="current === index"
            :aria-label="`查看第 ${index + 1} 张图片`"
            :class="{ 'is-active': current === index }"
            @click="goTo(index)"
          />
        </div>
      </div>

      <button type="button" class="carousel-arrow previous" aria-label="上一张图片" @click="previous">
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path d="m14.5 6.5-5.5 5.5 5.5 5.5" />
        </svg>
      </button>
      <button type="button" class="carousel-arrow next" aria-label="下一张图片" @click="next">
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path d="m9.5 6.5 5.5 5.5-5.5 5.5" />
        </svg>
      </button>
      <button
        v-if="!reducedMotion"
        type="button"
        class="carousel-toggle"
        :aria-label="manualPaused ? '继续自动播放' : '暂停自动播放'"
        :aria-pressed="manualPaused"
        @click="togglePlayback"
      >
        <svg v-if="manualPaused" class="toggle-icon" viewBox="0 0 12 12" aria-hidden="true">
          <path class="toggle-fill" d="M3.2 2.2 9.7 6 3.2 9.8Z" />
        </svg>
        <svg v-else class="toggle-icon" viewBox="0 0 12 12" aria-hidden="true">
          <path d="M3.5 2.5v7M8.5 2.5v7" />
        </svg>
        {{ manualPaused ? '播放' : '暂停' }}
      </button>
    </template>
  </section>
</template>

<style scoped>
.photo-carousel {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 240px;
  overflow: hidden;
  background: #dfe8e3;
  border-radius: inherit;
  isolation: isolate;
}

.carousel-viewport,
.carousel-track,
.carousel-slide {
  width: 100%;
  height: 100%;
  margin: 0;
}

.carousel-viewport {
  overflow: hidden;
}

.carousel-track {
  display: flex;
  transition: transform 0.72s cubic-bezier(0.22, 1, 0.36, 1);
  will-change: transform;
}

.carousel-slide {
  position: relative;
  flex: 0 0 100%;
  overflow: hidden;
}

.carousel-slide img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  user-select: none;
  transform: scale(1.001);
  transition: transform 1.1s cubic-bezier(0.22, 1, 0.36, 1);
}

.carousel-slide.is-active img,
.photo-carousel:hover .carousel-slide.is-active img {
  transform: scale(1.022);
}

.carousel-meta {
  position: absolute;
  z-index: 2;
  top: 16px;
  left: 16px;
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 38px;
  padding: 0 11px;
  color: #fff;
  background: rgba(10, 42, 38, 0.72);
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 999px;
  backdrop-filter: blur(9px);
}

.carousel-count {
  display: inline-flex;
  align-items: baseline;
  gap: 4px;
  font-size: 11px;
  font-variant-numeric: tabular-nums;
}

.carousel-count strong {
  font-size: 13px;
}

.carousel-count i {
  color: rgba(255, 255, 255, 0.48);
  font-style: normal;
}

.carousel-dots {
  display: flex;
  align-items: center;
  gap: 0;
}

.carousel-dots button {
  display: grid;
  width: 28px;
  height: 28px;
  padding: 0;
  background: transparent;
  border: 0;
  border-radius: 50%;
  cursor: pointer;
  place-items: center;
}

.carousel-dots button::after {
  display: block;
  width: 5px;
  height: 5px;
  margin: auto;
  background: rgba(255, 255, 255, 0.48);
  border-radius: 999px;
  content: "";
  transition: width 0.22s ease, background-color 0.22s ease;
}

.carousel-dots button.is-active::after {
  width: 15px;
  background: #f5b195;
}

.carousel-arrow {
  position: absolute;
  z-index: 2;
  top: 50%;
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  padding: 0;
  color: #fff;
  background: rgba(10, 42, 38, 0.68);
  border: 1px solid rgba(255, 255, 255, 0.17);
  border-radius: 50%;
  cursor: pointer;
  transform: translateY(-50%);
  backdrop-filter: blur(8px);
  transition: background-color 0.18s ease, transform 0.18s ease;
}

.carousel-arrow:hover {
  background: rgba(22, 119, 255, 0.94);
  transform: translateY(-50%) scale(1.05);
}

.carousel-arrow svg {
  width: 20px;
  height: 20px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.8;
}

.carousel-arrow.previous {
  left: 14px;
}

.carousel-arrow.next {
  right: 14px;
}

.carousel-toggle {
  position: absolute;
  z-index: 2;
  top: 14px;
  right: 14px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 44px;
  padding: 0 12px;
  color: #fff;
  background: rgba(10, 42, 38, 0.7);
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 999px;
  cursor: pointer;
  font: inherit;
  font-size: 12px;
  font-weight: 650;
  backdrop-filter: blur(9px);
}

.toggle-icon {
  width: 11px;
  height: 11px;
  fill: none;
  stroke: #f2aa8e;
  stroke-linecap: round;
  stroke-width: 1.6;
}

.toggle-icon .toggle-fill {
  fill: #f2aa8e;
  stroke: none;
}

.photo-carousel button:focus-visible {
  outline: 3px solid rgba(245, 177, 149, 0.85);
  outline-offset: 2px;
}

@media (prefers-reduced-motion: reduce) {
  .carousel-track,
  .carousel-slide img,
  .carousel-dots button::after,
  .carousel-arrow {
    transition: none;
  }
}

@media (max-width: 560px) {
  .carousel-meta {
    top: 12px;
    left: 12px;
  }

  .carousel-arrow {
    width: 44px;
    height: 44px;
  }

  .carousel-arrow.previous {
    left: 10px;
  }

  .carousel-arrow.next {
    right: 10px;
  }

  .carousel-toggle {
    top: 12px;
    right: 10px;
    min-height: 44px;
    padding-inline: 13px;
  }

}
</style>
