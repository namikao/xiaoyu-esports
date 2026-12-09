<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">客服</h2>
        <p class="xy-sub">
          已注册账号可设为客服，App「客服」页按顺序显示头像；客服本人登录后看到「我的会话」。
        </p>
      </div>
      <a-space wrap>
        <a-input v-model="q" placeholder="搜 QQ 号 / 昵称" allow-clear style="width: 220px" @press-enter="load" />
        <a-checkbox v-model="onlyAgents">只看客服</a-checkbox>
        <a-button :loading="loading" @click="load">刷新</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <a-table :data="rows" :loading="loading" :pagination="false" row-key="id" size="small" :scroll="{ x: 'max-content' }">
        <template #columns>
          <a-table-column title="头像" :width="70">
            <template #cell="{ record }">
              <img v-if="record.avatar" :src="record.avatar" class="av" alt="" />
              <div v-else class="av av-ph">{{ (record.nick || '?').slice(0, 1) }}</div>
            </template>
          </a-table-column>
          <a-table-column title="用户" :width="240">
            <template #cell="{ record }">
              <div class="nick">{{ record.nick }}</div>
              <div class="xy-sub">{{ record.email }} · #{{ record.id }}</div>
            </template>
          </a-table-column>
          <a-table-column title="客服" :width="110">
            <template #cell="{ record }">
              <a-switch :model-value="record.is_agent" :loading="busyId === record.id" @change="toggleAgent(record, !!$event)" />
            </template>
          </a-table-column>
          <a-table-column title="在线" :width="110">
            <template #cell="{ record }">
              <a-switch
                :model-value="record.online"
                :disabled="!record.is_agent"
                :loading="busyId === record.id"
                @change="saveAgent(record, { online: !!$event })"
              />
            </template>
          </a-table-column>
          <a-table-column title="排序（小在前）" :width="150">
            <template #cell="{ record }">
              <a-input-number
                :model-value="record.sort_order"
                :disabled="!record.is_agent"
                :min="0"
                :max="9999"
                size="small"
                @change="(v) => saveAgent(record, { sort_order: Number(v) || 0 })"
              />
            </template>
          </a-table-column>
          <a-table-column title="注册时间" data-index="created_at" :width="170" />
        </template>
      </a-table>
      <a-empty v-if="!rows.length && !loading" description="没搜到用户" />
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const rows = ref([])
const loading = ref(false)
const busyId = ref(0)
const q = ref('')
const onlyAgents = ref(false)

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/users?limit=200' + (q.value.trim() ? `&q=${encodeURIComponent(q.value.trim())}` : ''))
    let items = r.items || []
    if (onlyAgents.value) items = items.filter((it) => it.is_agent)
    rows.value = items
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

async function toggleAgent(rec, on) {
  busyId.value = rec.id
  try {
    if (on) {
      await api('/api/admin/service/agents', {
        method: 'POST',
        body: JSON.stringify({ user_id: rec.id, sort_order: rec.sort_order || 0, online: true }),
      })
      rec.is_agent = true
      rec.online = true
      Message.success(`已设 ${rec.nick} 为客服`)
    } else {
      await api(`/api/admin/service/agents/${rec.id}`, { method: 'DELETE' })
      rec.is_agent = false
      rec.online = false
      Message.success('已取消客服')
    }
    if (onlyAgents.value) load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    busyId.value = 0
  }
}

async function saveAgent(rec, patch) {
  if (!rec.is_agent) return
  busyId.value = rec.id
  try {
    await api('/api/admin/service/agents', {
      method: 'POST',
      body: JSON.stringify({
        user_id: rec.id,
        sort_order: patch.sort_order ?? rec.sort_order ?? 0,
        online: patch.online ?? rec.online,
      }),
    })
    Object.assign(rec, patch)
    Message.success('已保存')
  } catch (e) {
    Message.error(e.message)
  } finally {
    busyId.value = 0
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
.av {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  object-fit: cover;
  display: block;
}
.av-ph {
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, var(--xy-blue), var(--xy-cyan));
  color: #fff;
  font-weight: 700;
}
.nick {
  font-weight: 600;
}
.xy-sub {
  word-break: break-word;
}
@media (max-width: 768px) {
  .head {
    align-items: stretch;
  }
  .head > .arco-space {
    width: 100%;
  }
}
</style>
