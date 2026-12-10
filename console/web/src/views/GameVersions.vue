<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">游戏版本</h2>
        <p class="xy-sub">
          球球大作战与破晓直装都从蓝奏云分享目录抓取（只存文件名和大小，APK 不进服务器磁盘）。
          蓝奏失效时可手动上传 APK 到对象存储兜底。缓存超过 6 小时会标记为过期。
        </p>
      </div>
      <a-space wrap>
        <a-radio-group v-model="app" type="button" @change="load">
          <a-radio value="bob">球球大作战</a-radio>
          <a-radio value="poxiao">破晓直装</a-radio>
        </a-radio-group>
        <a-button type="primary" :loading="refreshing" @click="refresh">抓取最新</a-button>
        <a-button @click="openUpload">手动上传</a-button>
        <a-button :loading="loading" @click="load">刷新列表</a-button>
      </a-space>
    </div>

    <a-alert v-if="error" type="error" closable @close="error = ''">
      <template #title>操作失败</template>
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
          <a-table-column title="文件名 / 版本名" data-index="name" ellipsis />
          <a-table-column title="来源" :width="90">
            <template #cell="{ record }">
              <a-tag :color="record.source === 'manual' ? 'orange' : 'arcoblue'" size="small">
                {{ record.source === 'manual' ? '手动上传' : '蓝奏' }}
              </a-tag>
            </template>
          </a-table-column>
          <a-table-column title="大小" :width="110">
            <template #cell="{ record }">
              <span class="xy-sub">{{ fmtSize(record.size) }}</span>
            </template>
          </a-table-column>
          <a-table-column title="key" :width="170">
            <template #cell="{ record }"><span class="code">{{ record.key }}</span></template>
          </a-table-column>
          <a-table-column title="操作" :width="100" fixed="right">
            <template #cell="{ record }">
              <a-popconfirm
                v-if="record.source === 'manual'"
                content="确定删除这个手动上传的版本？对象存储里的文件也会删掉。"
                @ok="del(record)"
              >
                <a-button size="mini" status="danger">删除</a-button>
              </a-popconfirm>
              <span v-else class="xy-sub">-</span>
            </template>
          </a-table-column>
        </template>
      </a-table>
    </div>

    <a-modal
      v-model:visible="uploadVisible"
      title="手动上传游戏包"
      width="520px"
      :fullscreen="isMobile"
      :ok-loading="uploading"
      :ok-button-props="{ disabled: !file }"
      ok-text="上传"
      @ok="doUpload"
    >
      <a-form layout="vertical">
        <a-form-item label="APK 文件" required>
          <input ref="fileEl" type="file" accept=".apk" @change="onFile" />
          <div class="xy-sub" style="margin-top: 6px">
            {{ file ? `${file.name} · ${fmtSize(file.size)}` : '最大 300MB' }}
          </div>
        </a-form-item>
        <a-form-item label="版本名" required>
          <a-input v-model="versionName" placeholder="列表里显示的名字，例如 破晓_直装 2.1.0" :max-length="80" />
        </a-form-item>
      </a-form>
      <a-progress v-if="uploading" :percent="progress" size="small" />
    </a-modal>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api, fmtSize, uploadWithProgress } from '../api'

const mq = window.matchMedia('(max-width: 768px)')
const isMobile = ref(mq.matches)
const onMq = (e) => (isMobile.value = e.matches)

const app = ref('bob')
const items = ref([])
const loading = ref(false)
const refreshing = ref(false)
const stale = ref(false)
const updated_at = ref('')
const error = ref('')

const uploadVisible = ref(false)
const uploading = ref(false)
const progress = ref(0)
const file = ref(null)
const versionName = ref('')
const fileEl = ref(null)

async function load() {
  loading.value = true
  try {
    const r = await api(`/api/admin/game/versions?app=${app.value}`)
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
    const r = await api(`/api/admin/game/refresh?app=${app.value}`, { method: 'POST' })
    Message.success(`已抓取 ${r.count} 个版本`)
    await load()
  } catch (e) {
    error.value = e.message
    Message.error(e.message)
  } finally {
    refreshing.value = false
  }
}

function openUpload() {
  file.value = null
  versionName.value = ''
  progress.value = 0
  uploadVisible.value = true
}

function onFile(e) {
  file.value = e.target.files?.[0] || null
}

async function doUpload() {
  if (!file.value) return Message.warning('先选一个 APK')
  if (!versionName.value.trim()) return Message.warning('填一下版本名')
  uploading.value = true
  progress.value = 0
  try {
    const fd = new FormData()
    fd.append('app', app.value)
    fd.append('name', versionName.value.trim())
    fd.append('file', file.value)
    await uploadWithProgress('/api/admin/game/upload', fd, (p) => {
      progress.value = Math.round(p * 100)
    })
    Message.success('已上传，列表里可以看到')
    uploadVisible.value = false
    await load()
  } catch (e) {
    error.value = e.message
    Message.error(e.message)
  } finally {
    uploading.value = false
  }
}

async function del(rec) {
  try {
    await api(`/api/admin/game/versions/${encodeURIComponent(rec.key)}?app=${app.value}`, {
      method: 'DELETE',
    })
    Message.success('已删除')
    await load()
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
.meta {
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 12px;
  font-size: 12px;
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
