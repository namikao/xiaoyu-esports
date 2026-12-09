<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">Start 模块</h2>
        <p class="xy-sub">App「启动」页的模块卡片；SO 由这里上传，服务器会打共享 APK</p>
      </div>
      <a-space wrap>
        <a-button :loading="loading" @click="load">刷新</a-button>
        <a-button type="primary" @click="openCreate">新建模块</a-button>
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
          <a-table-column title="#" data-index="id" :width="56" />
          <a-table-column title="名称" data-index="title" ellipsis />
          <a-table-column title="状态" :width="150">
            <template #cell="{ record }">
              <a-tag :color="record.published ? 'green' : 'gray'" size="small">{{ record.published ? '已发布' : '草稿' }}</a-tag>
              <a-tag :color="record.online ? 'arcoblue' : 'gray'" size="small">{{ record.online ? '在线' : '离线' }}</a-tag>
            </template>
          </a-table-column>
          <a-table-column title="角标" data-index="badge" :width="80" />
          <a-table-column title="SO" :width="180">
            <template #cell="{ record }">
              <span v-if="record.has_so" class="xy-sub">{{ record.so_name || '已上传' }} · {{ fmtSize(record.so_size) }}</span>
              <span v-else class="xy-sub">未上传</span>
            </template>
          </a-table-column>
          <a-table-column title="操作" :width="230" fixed="right">
            <template #cell="{ record }">
              <a-button size="mini" @click="openEdit(record)">编辑</a-button>
              <a-button size="mini" style="margin-left: 6px" :loading="uploadingId === record.id" @click="pickSo(record)">
                上传 SO
              </a-button>
              <a-popconfirm content="确定删除这个模块？" @ok="del(record)">
                <a-button size="mini" status="danger" style="margin-left: 6px">删除</a-button>
              </a-popconfirm>
            </template>
          </a-table-column>
        </template>
      </a-table>
    </div>

    <input ref="soEl" type="file" accept=".so" hidden @change="onSo" />

    <a-modal
      v-model:visible="visible"
      :title="form.id ? '编辑模块' : '新建模块'"
      width="560px"
      :fullscreen="isMobile"
      @ok="save"
      :ok-loading="saving"
    >
      <a-form :model="form" layout="vertical">
        <a-form-item label="名称" required>
          <a-input v-model="form.title" :max-length="80" />
        </a-form-item>
        <a-form-item label="描述">
          <a-textarea v-model="form.description" :auto-size="{ minRows: 2, maxRows: 5 }" :max-length="400" />
        </a-form-item>
        <a-space size="large" wrap>
          <a-form-item label="角标数字" style="margin: 0">
            <a-input-number v-model="form.badge" :min="0" :max="999999" />
          </a-form-item>
          <a-form-item label="排序（小在前）" style="margin: 0">
            <a-input-number v-model="form.sort_order" :min="0" :max="99999" />
          </a-form-item>
        </a-space>
        <a-space style="margin-top: 14px">
          <a-switch v-model="form.online" /><span>在线</span>
          <a-switch v-model="form.published" style="margin-left: 16px" /><span>发布</span>
        </a-space>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api, fmtSize } from '../api'

const mq = window.matchMedia('(max-width: 768px)')
const isMobile = ref(mq.matches)
const onMq = (e) => (isMobile.value = e.matches)

const items = ref([])
const loading = ref(false)
const visible = ref(false)
const saving = ref(false)
const uploadingId = ref(0)
const soEl = ref(null)
const soTarget = ref(null)
const empty = { id: 0, title: '', description: '', badge: 0, sort_order: 0, online: true, published: true }
const form = reactive({ ...empty })

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/start/modules')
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
    description: rec.description || '',
    badge: rec.badge ?? 0,
    sort_order: rec.sort_order ?? 0,
    online: !!rec.online,
    published: !!rec.published,
  })
  visible.value = true
}

async function save() {
  if (!form.title.trim()) return Message.warning('名称不能为空')
  saving.value = true
  try {
    const body = JSON.stringify({
      title: form.title.trim(),
      description: form.description.trim(),
      badge: Number(form.badge) || 0,
      sort_order: Number(form.sort_order) || 0,
      online: form.online,
      published: form.published,
    })
    if (form.id) await api(`/api/admin/start/modules/${form.id}`, { method: 'PUT', body })
    else await api('/api/admin/start/modules', { method: 'POST', body })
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
    await api(`/api/admin/start/modules/${rec.id}`, { method: 'DELETE' })
    Message.success('已删除')
    load()
  } catch (e) {
    Message.error(e.message)
  }
}

function pickSo(rec) {
  soTarget.value = rec
  soEl.value?.click()
}

async function onSo(e) {
  const file = e.target.files?.[0]
  e.target.value = ''
  if (!file || !soTarget.value) return
  const rec = soTarget.value
  uploadingId.value = rec.id
  try {
    const fd = new FormData()
    fd.append('file', file)
    await api(`/api/admin/start/modules/${rec.id}/so`, { method: 'POST', body: fd })
    Message.success('SO 已上传')
    load()
  } catch (err) {
    Message.error(err.message)
  } finally {
    uploadingId.value = 0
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
