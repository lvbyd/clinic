<script setup>
import clinicEmblem from '../assets/images/clinic-emblem.svg'
import loginVisual from '../assets/illustrations/login.webp'

defineProps({
  title: { type: String, required: true },
  description: { type: String, required: true }
})
</script>

<template>
  <div class="auth-page">
    <main class="auth-shell">
      <aside class="auth-visual">
        <img
          :src="loginVisual"
          alt="社区门诊在线医疗服务插画"
          width="1600"
          height="1066"
          loading="eager"
          decoding="async"
        />
        <div class="auth-overlay">
          <div class="auth-visual-top">
            <strong>社区卫生服务</strong>
            <span>患者 · 医护 · 药房 · 收费</span>
          </div>

          <div class="auth-visual-copy">
            <h2>让每一次就诊，<br />都有清楚的下一步。</h2>
            <p>从预约挂号到缴费取药，关键进度集中呈现，需要时再回来查看。</p>
          </div>

          <div class="auth-visual-services">
            <div>
              <strong>在线预约</strong>
              <small>科室、医生与号源</small>
            </div>
            <div>
              <strong>处方可查</strong>
              <small>药品、用法与状态</small>
            </div>
            <div>
              <strong>缴费取药</strong>
              <small>支付、取药与退费</small>
            </div>
          </div>

          <div class="auth-visual-foot">
            <span class="auth-status-dot" />
            <span>全流程门诊服务入口</span>
          </div>
        </div>
      </aside>

      <section class="auth-panel">
        <div class="auth-topbar">
          <router-link class="auth-brand" to="/">
            <img :src="clinicEmblem" alt="" />
            <span>
              <strong>社区医院门诊</strong>
              <small>诊疗与药房管理系统</small>
            </span>
          </router-link>
          <router-link class="auth-back-home" to="/">返回首页</router-link>
        </div>

        <div class="auth-heading">
          <h1>{{ title }}</h1>
          <p>{{ description }}</p>
        </div>

        <slot />
        <slot name="footer" />
        <slot name="demo" />
      </section>
    </main>
  </div>
</template>

<style src="../styles/auth-shell.css"></style>
