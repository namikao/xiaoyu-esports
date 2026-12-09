<template>
  <div class="wrap">
    <div class="glow"></div>
    <div class="card">
      <div class="logo">小雨</div>
      <h1 class="xy-title">小雨电竞 · 运营后台</h1>
      <p class="xy-sub">开机图、默认背景、公告、模块，都在这里管</p>
      <a-input-password
        v-model="pwd"
        size="large"
        placeholder="后台管理密码"
        allow-clear
        @press-enter="submit"
      />
      <a-button type="primary" size="large" long :loading="loading" @click="submit">进入控制台</a-button>
      <div class="err" v-if="err">{{ err }}</div>
      <p class="hint">密码与旧后台（:8080/admin）一致</p>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, auth } from '../api'

const pwd = ref('')
const loading = ref(false)
const err = ref('')
const router = useRouter()
const route = useRoute()

async function submit() {
  if (!pwd.value.trim() || loading.value) return
  loading.value = true
  err.value = ''
  try {
    await api('/api/admin/login', { method: 'POST', body: JSON.stringify({ password: pwd.value.trim() }) })
    auth.logged = true
    auth.checked = true
    router.replace(route.query.next || '/appearance')
  } catch (e) {
    err.value = e.message === '未登录' ? '密码不对，再试一次' : e.message
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.wrap {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 20px;
  position: relative;
  overflow: hidden;
}
.glow {
  position: absolute;
  inset: -20% -10%;
  background:
    radial-gradient(600px 300px at 20% 20%, rgba(46, 107, 255, 0.25), transparent 60%),
    radial-gradient(500px 300px at 80% 10%, rgba(47, 216, 255, 0.18), transparent 60%);
  pointer-events: none;
}
.card {
  width: min(420px, 100%);
  background: rgba(16, 23, 38, 0.82);
  border: 1px solid var(--xy-border);
  border-radius: 22px;
  padding: 32px 28px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  position: relative;
  backdrop-filter: blur(18px);
}
.logo {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  font-weight: 800;
  color: #fff;
  background: linear-gradient(135deg, var(--xy-blue), var(--xy-cyan));
}
.err {
  color: #ff7d7d;
  font-size: 12.5px;
}
.hint {
  color: var(--xy-sub);
  font-size: 11.5px;
  text-align: center;
  margin: 0;
}
@media (max-width: 768px) {
  .wrap {
    padding: 16px;
    min-height: 100dvh;
  }
  .card {
    padding: 24px 18px;
    border-radius: 18px;
  }
  .card h1 {
    font-size: 20px;
  }
}
</style>
