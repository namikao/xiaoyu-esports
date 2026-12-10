<template>
  <a-layout v-if="isShell" class="shell">
    <a-layout-sider v-if="!narrow" :width="214" class="sider">
      <div class="brand">
        <div class="logo">小雨</div>
        <div>
          <div class="brand-name">小雨电竞</div>
          <div class="brand-sub">XS CONSOLE · v0.1</div>
        </div>
      </div>
      <a-menu :selected-keys="[route.path]" @menu-item-click="go">
        <a-menu-item v-for="m in menus" :key="m.path">{{ m.label }}</a-menu-item>
      </a-menu>
      <div class="sider-foot">对象存储 · 已接管图片</div>
    </a-layout-sider>

    <a-drawer v-model:visible="drawer" placement="left" :width="250" :footer="false" title="小雨电竞">
      <a-menu :selected-keys="[route.path]" @menu-item-click="go">
        <a-menu-item v-for="m in menus" :key="m.path">{{ m.label }}</a-menu-item>
      </a-menu>
    </a-drawer>

    <a-layout>
      <a-layout-header class="topbar">
        <div class="top-left">
          <a-button v-if="narrow" class="nav-btn" @click="drawer = true">☰</a-button>
          <span v-if="narrow" class="top-brand">小雨电竞</span>
          <span v-else class="top-hint">图片走 RainYun 对象存储 · 不占服务器</span>
        </div>
        <a-space>
          <a-button size="small" status="danger" @click="logout">退出</a-button>
        </a-space>
      </a-layout-header>
      <a-layout-content class="content">
        <router-view />
      </a-layout-content>
    </a-layout>
  </a-layout>
  <router-view v-else />
</template>

<script setup>
import { computed, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, auth } from './api'

const route = useRoute()
const router = useRouter()

const isShell = computed(() => route.path !== '/login')

const menus = [
  { path: '/appearance', label: '外观 · 开机图' },
  { path: '/media', label: '素材库' },
  { path: '/announcements', label: '官方公告' },
  { path: '/service', label: '客服' },
  { path: '/users', label: '用户管理' },
  { path: '/lottery', label: '抽奖' },
  { path: '/cards', label: '卡密管理' },
  { path: '/lottery-logs', label: '抽奖记录' },
  { path: '/version', label: '版本更新' },
  { path: '/redeems', label: '兑换码' },
  { path: '/modules', label: 'Start 模块' },
  { path: '/inject', label: '注入库 · SO' },
  { path: '/game', label: '球球版本' },
  { path: '/feedback', label: '意见反馈' },
  { path: '/chat', label: '客服会话' },
  { path: '/config', label: 'App 配置' },
  { path: '/smtp', label: '发信邮箱' },
  { path: '/settings', label: '账号安全' },
]

// 1024px 以下不显示固定 sider，改用抽屉
const mq = window.matchMedia('(max-width: 1023px)')
const narrow = ref(mq.matches)
const drawer = ref(false)

function onResize(e) {
  narrow.value = e.matches
  if (!e.matches) drawer.value = false
}
mq.addEventListener('change', onResize)
onUnmounted(() => mq.removeEventListener('change', onResize))

function go(path) {
  drawer.value = false
  router.push(path)
}

async function logout() {
  try {
    await api('/api/admin/logout', { method: 'POST' })
  } catch {}
  auth.logged = false
  router.push('/login')
}
</script>

<style scoped>
.shell {
  min-height: 100vh;
}

.sider {
  border-right: 1px solid var(--xy-border);
  background: rgba(9, 14, 26, 0.7) !important;
  backdrop-filter: blur(12px);
  padding: 16px 10px;
  display: flex;
  flex-direction: column;
}

.brand {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 6px 8px 18px;
}

.logo {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  font-weight: 800;
  font-size: 13px;
  color: #fff;
  background: linear-gradient(135deg, var(--xy-blue), var(--xy-cyan));
}

.brand-name {
  font-weight: 700;
  font-size: 14px;
}

.brand-sub {
  color: var(--xy-sub);
  font-size: 10.5px;
  letter-spacing: 1px;
}

.sider-foot {
  margin-top: auto;
  padding: 14px 8px 4px;
  color: var(--xy-sub);
  font-size: 11px;
}

.topbar {
  height: auto;
  padding: 16px 26px 4px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: nowrap;
  gap: 12px;
}

.top-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.top-hint {
  color: var(--xy-sub);
  font-size: 11.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nav-btn {
  flex: none;
}

.top-brand {
  font-weight: 700;
  font-size: 14px;
  white-space: nowrap;
}

.content {
  padding: 14px 26px 40px;
}

@media (max-width: 1023px) {
  .topbar {
    padding: 12px 12px 4px;
  }
  .content {
    padding: 12px 16px 30px;
  }
}

@media (max-width: 767px) {
  .content {
    padding: 12px;
  }
}
</style>
