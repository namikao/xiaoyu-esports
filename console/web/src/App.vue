<template>
  <a-layout v-if="isShell" class="shell">
    <a-layout-sider :width="214" :collapsed-width="0" breakpoint="lg" class="sider">
      <div class="brand">
        <div class="logo">小雨</div>
        <div>
          <div class="brand-name">小雨电竞</div>
          <div class="brand-sub">XS CONSOLE · v0.1</div>
        </div>
      </div>
      <a-menu :selected-keys="[route.path]" @menu-item-click="(k) => router.push(k)">
        <a-menu-item key="/appearance">外观 · 开机图</a-menu-item>
        <a-menu-item key="/media">素材库</a-menu-item>
        <a-menu-item key="/announcements">官方公告</a-menu-item>
        <a-menu-item key="/service">客服</a-menu-item>
        <a-menu-item key="/lottery">抽奖</a-menu-item>
        <a-menu-item key="/lottery-logs">抽奖记录</a-menu-item>
        <a-menu-item key="/version">版本更新</a-menu-item>
        <a-menu-item key="/redeems">兑换码</a-menu-item>
        <a-menu-item key="/modules">Start 模块</a-menu-item>
        <a-menu-item key="/feedback">意见反馈</a-menu-item>
        <a-menu-item key="/chat">客服会话</a-menu-item>
        <a-menu-item key="/config">App 配置</a-menu-item>
        <a-menu-item key="/smtp">发信邮箱</a-menu-item>
      </a-menu>
      <div class="sider-foot">对象存储 · 已接管图片</div>
    </a-layout-sider>
    <a-layout>
      <a-layout-header class="topbar">
        <div class="top-hint">图片走 RainYun 对象存储 · 不占服务器</div>
        <a-space>
          <a-button size="small" @click="goOld">旧后台</a-button>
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
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, auth } from './api'

const route = useRoute()
const router = useRouter()

const isShell = computed(() => route.path !== '/login')
function goOld() {
  window.open('http://189.105.81.196:8080/admin', '_blank')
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
  gap: 12px;
}

.top-hint {
  color: var(--xy-sub);
  font-size: 11.5px;
}

.content {
  padding: 14px 26px 40px;
}

@media (max-width: 760px) {
  .content {
    padding: 10px 12px 30px;
  }
  .topbar {
    padding: 14px 12px 6px;
  }
}
</style>
