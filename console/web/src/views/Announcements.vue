<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">官方公告</h2>
        <p class="xy-sub">App 首页弹出/公告页读取的就是这里的内容</p>
      </div>
      <a-space wrap>
        <a-button :loading="loading" @click="load">刷新</a-button>
        <a-button type="primary" @click="openCreate">新建公告</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <a-table
        :data="items"
        :loading="loading"
        :pagination="false"
        row-key="id"
        size="small"
        :scroll="{ x: 'max-content' }"
      >
        <template #columns>
          <a-table-column title="#" data-index="id" :width="60" />
          <a-table-column title="标题" data-index="title" ellipsis />
          <a-table-column title="状态" :width="150">
            <template #cell="{ record }">
              <a-tag :color="record.published ? 'green' : 'gray'" size="small">
                {{ record.published ? '已发布' : '草稿' }}
              </a-tag>
              <a-tag v-if="record.pinned" size="small" color="orange">置顶</a-tag>
            </template>
          </a-table-column>
          <a-table-column title="更新时间" data-index="updated_at" :width="170" />
          <a-table-column title="操作" :width="150" fixed="right">
            <template #cell="{ record }">
              <a-button size="mini" @click="openEdit(record)">编辑</a-button>
              <a-popconfirm content="确定删除这条公告？" @ok="del(record)">
                <a-button size="mini" status="danger" style="margin-left: 6px">删除</a-button>
              </a-popconfirm>
            </template>
          </a-table-column>
        </template>
      </a-table>
    </div>

    <a-modal
      v-model:visible="visible"
      :title="form.id ? '编辑公告' : '新建公告'"
      width="640px"
      :fullscreen="isMobile"
      @ok="save"
      :ok-loading="saving"
    >
      <a-form :model="form" layout="vertical">
        <a-form-item label="标题" required>
          <a-input v-model="form.title" :max-length="120" show-word-limit />
        </a-form-item>
        <a-form-item label="摘要">
          <a-input v-model="form.summary" />
        </a-form-item>
        <a-form-item label="正文（支持 Markdown）">
          <a-textarea v-model="form.content" :auto-size="{ minRows: 8, maxRows: 18 }" />
        </a-form-item>
        <a-space>
          <a-switch v-model="form.published" />
          <span>立即发布</span>
          <a-switch v-model="form.pinned" style="margin-left: 16px" />
          <span>置顶</span>
        </a-space>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const mq = window.matchMedia('(max-width: 768px)')
const isMobile = ref(mq.matches)
const onMq = (e) => (isMobile.value = e.matches)

const items = ref([])
const loading = ref(false)
const visible = ref(false)
const saving = ref(false)
const empty = { id: 0, title: '', summary: '', content: '', published: true, pinned: false }
const form = reactive({ ...empty })

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/announcements')
    items.value = r.items || []
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, empty)
  visible.value = true
}

function openEdit(rec) {
  Object.assign(form, {
    id: rec.id,
    title: rec.title,
    summary: rec.summary || '',
    content: rec.content || '',
    published: !!rec.published,
    pinned: !!rec.pinned,
  })
  visible.value = true
}

async function save() {
  if (!form.title.trim()) return Message.warning('标题不能为空')
  saving.value = true
  try {
    const body = JSON.stringify({
      title: form.title.trim(),
      summary: form.summary,
      content: form.content,
      published: form.published,
      pinned: form.pinned,
    })
    if (form.id) await api(`/api/admin/announcements/${form.id}`, { method: 'PUT', body })
    else await api('/api/admin/announcements', { method: 'POST', body })
    Message.success('已保存')
    visible.value = false
    load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    saving.value = false
  }
}

async function del(rec) {
  try {
    await api(`/api/admin/announcements/${rec.id}`, { method: 'DELETE' })
    Message.success('已删除')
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
