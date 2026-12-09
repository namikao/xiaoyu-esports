<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">App 配置</h2>
        <p class="xy-sub">8080 主服务的 app_config 键值对，App 通过 /api/v1/config 读取</p>
      </div>
      <a-space wrap>
        <a-button @click="addRow">添加一项</a-button>
        <a-button :loading="loading" @click="load">刷新</a-button>
        <a-button type="primary" :loading="saving" @click="save">保存</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <a-spin :loading="loading" style="width: 100%">
        <div v-for="(row, i) in rows" :key="i" class="row">
          <a-input v-model="row.k" class="k" placeholder="键，如 shop_url" />
          <a-input v-model="row.v" class="v" placeholder="值" />
          <a-button status="danger" size="small" @click="rows.splice(i, 1)">删除</a-button>
        </div>
        <a-empty v-if="!rows.length" description="还没有配置项" />
      </a-spin>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const rows = ref([])
const loading = ref(false)
const saving = ref(false)

async function load() {
  loading.value = true
  try {
    const kv = await api('/api/admin/config')
    rows.value = Object.entries(kv || {}).map(([k, v]) => ({ k, v: String(v) }))
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function addRow() {
  rows.value.push({ k: '', v: '' })
}

async function save() {
  const items = {}
  for (const r of rows.value) {
    if (r.k.trim()) items[r.k.trim()] = r.v
  }
  saving.value = true
  try {
    await api('/api/admin/config', { method: 'PUT', body: JSON.stringify({ items }) })
    Message.success('配置已保存')
    load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    saving.value = false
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
.row {
  display: flex;
  gap: 10px;
  margin-bottom: 8px;
  align-items: center;
}
.row .k {
  flex: 0 0 32%;
  min-width: 0;
}
.row .v {
  flex: 1;
  min-width: 0;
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
  .row {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }
  .row .k,
  .row .v {
    flex: 0 0 auto;
    width: 100%;
  }
  .row > .arco-btn {
    width: 100%;
  }
}
</style>
