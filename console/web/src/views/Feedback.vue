<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">意见反馈</h2>
        <p class="xy-sub">App 里用户提交的反馈，回复会存进数据库</p>
      </div>
      <a-space wrap>
        <a-select v-model="filter" :style="{ width: '140px' }" size="small" @change="load">
          <a-option value="">全部</a-option>
          <a-option value="open">待处理</a-option>
          <a-option value="done">已处理</a-option>
        </a-select>
        <a-button :loading="loading" @click="load">刷新</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <a-table
        :data="items"
        :loading="loading"
        :pagination="pagination"
        row-key="id"
        size="small"
        :scroll="{ x: 'max-content' }"
      >
        <template #columns>
          <a-table-column title="#" data-index="id" :width="56" />
          <a-table-column title="分类" data-index="category" :width="100" />
          <a-table-column title="内容" data-index="content" ellipsis />
          <a-table-column title="联系方式" data-index="contact" :width="150" ellipsis>
            <template #cell="{ record }">{{ record.contact || '-' }}</template>
          </a-table-column>
          <a-table-column title="版本" data-index="app_version" :width="90" />
          <a-table-column title="时间" data-index="created_at" :width="160" />
          <a-table-column title="状态" :width="90">
            <template #cell="{ record }">
              <a-tag :color="record.status === 'open' ? 'orange' : 'green'" size="small">
                {{ record.status === 'open' ? '待处理' : '已处理' }}
              </a-tag>
            </template>
          </a-table-column>
          <a-table-column title="操作" :width="190" fixed="right">
            <template #cell="{ record }">
              <a-button size="mini" @click="openReply(record)">回复</a-button>
              <a-button size="mini" style="margin-left: 6px" @click="toggle(record)">
                {{ record.status === 'open' ? '标记已处理' : '重新打开' }}
              </a-button>
            </template>
          </a-table-column>
        </template>
      </a-table>
    </div>

    <a-modal v-model:visible="visible" title="回复反馈" :fullscreen="isMobile" @ok="saveReply" :ok-loading="saving">
      <div class="quote">{{ current?.content }}</div>
      <a-textarea v-model="reply" placeholder="回复内容（会同时标记为已处理）" :auto-size="{ minRows: 4, maxRows: 10 }" />
    </a-modal>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const mq = window.matchMedia('(max-width: 768px)')
const isMobile = ref(mq.matches)
const onMq = (e) => (isMobile.value = e.matches)
const pagination = computed(() => (isMobile.value ? { pageSize: 5, simple: true } : { pageSize: 15 }))

const items = ref([])
const loading = ref(false)
const filter = ref('')
const visible = ref(false)
const saving = ref(false)
const current = ref(null)
const reply = ref('')

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/feedback' + (filter.value ? `?status=${filter.value}` : ''))
    items.value = r.items || []
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function openReply(rec) {
  current.value = rec
  reply.value = ''
  visible.value = true
}

async function saveReply() {
  if (!reply.value.trim()) return Message.warning('先写点内容')
  saving.value = true
  try {
    await api(`/api/admin/feedback/${current.value.id}`, {
      method: 'PATCH',
      body: JSON.stringify({ reply: reply.value.trim(), status: 'done' }),
    })
    Message.success('已回复')
    visible.value = false
    load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    saving.value = false
  }
}

async function toggle(rec) {
  try {
    await api(`/api/admin/feedback/${rec.id}`, {
      method: 'PATCH',
      body: JSON.stringify({ status: rec.status === 'open' ? 'done' : 'open' }),
    })
    load()
  } catch (e) {
    Message.error(e.message)
  }
}

onMounted(() => {
  mq.addEventListener('change', onMq)
  load()
})
onUnmounted(() => mq.removeEventListener('change', onMq))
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
/* 全局 style.css 把 td 背景设成全透明，固定列横向滚动时下层内容会透出来 */
:deep(.arco-table-col-fixed-right) {
  background: #111827 !important;
}
.quote {
  background: rgba(8, 13, 24, 0.6);
  border: 1px solid var(--xy-border);
  border-radius: 10px;
  padding: 10px 12px;
  margin-bottom: 12px;
  color: var(--xy-sub);
  font-size: 13px;
}
@media (max-width: 768px) {
  .head {
    align-items: stretch;
  }
  .head > .arco-space {
    width: 100%;
    justify-content: space-between;
  }
}
</style>
