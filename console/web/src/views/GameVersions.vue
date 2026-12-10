<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">球球版本</h2>
        <p class="xy-sub">
          从蓝奏云分享目录抓取各版本球球大作战 APK（只存文件名和大小，APK 不进服务器磁盘）。
          App 通过后端换链后直接下蓝奏的直链。缓存超过 6 小时会标记为过期。
        </p>
      </div>
      <a-space wrap>
        <a-button type="primary" :loading="refreshing" @click="refresh">抓取最新</a-button>
        <a-button :loading="loading" @click="load">刷新列表</a-button>
      </a-space>
    </div>

    <a-alert v-if="error" type="error" closable @close="error = ''">
      <template #title>抓取失败</template>
      {{ error }}
    </a-alert>
    <a-alert v-else-if="stale" type="warning">缓存已超过 6 小时，点「抓取最新」更新。</a-alert>

    <div class="xy-card">
      <div class="meta">
        <span class="xy-sub">共 {{ items.length }} 个版本</span>
        <span class="xy-sub">最近抓取：{{ updated_at || '还没有抓过' }}</span>
      </div>
      <a-table
        :data="items"
        :loading="loading"
        :pagination="false"
        row-key="key"
        size="small"
        :scroll="{ x: 'max-content' }"
      >
        <template #columns>
          <a-table-column title="文件名" data-index="name" ellipsis />
          <a-table-column title="大小" :width="110">
            <template #cell="{ record }">
              <span class="xy-sub">{{ fmtSize(record.size) }}</span>
            </template>
          </a-table-column>
          <a-table-column title="key" :width="170">
            <template #cell="{ record }"><span class="code">{{ record.key }}</span></template>
          </a-table-column>
        </template>
      </a-table>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api, fmtSize } from '../api'

const items = ref([])
const loading = ref(false)
const refreshing = ref(false)
const stale = ref(false)
const updated_at = ref('')
const error = ref('')

async function load() {
  loading.value = true
  try {
    const r = await api('/api/v1/game/versions?app=bob')
    items.value = r.items || []
    stale.value = !!r.stale
    updated_at.value = r.updated_at || ''
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

async function refresh() {
  refreshing.value = true
  error.value = ''
  try {
    const r = await api('/api/admin/game/refresh', { method: 'POST' })
    Message.success(`已抓取 ${r.count} 个版本`)
    await load()
  } catch (e) {
    error.value = e.message
    Message.error(e.message)
  } finally {
    refreshing.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: 10px;
}
.meta {
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 12px;
  font-size: 12px;
}
@media (max-width: 768px) {
  .head {
    align-items: stretch;
  }
  .head > .arco-space {
    width: 100%;
  }
  .head > .arco-space :deep(.arco-space-item) {
    flex: 1;
  }
  .head > .arco-space :deep(.arco-btn) {
    width: 100%;
  }
}
</style>
