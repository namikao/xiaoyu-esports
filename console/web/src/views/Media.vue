<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">素材库</h2>
        <p class="xy-sub">图片存在 RainYun 对象存储，不占服务器内存/磁盘。PNG / JPG / WEBP，单张 ≤ 8MB。</p>
      </div>
      <a-space wrap>
        <a-button :loading="loading" @click="load">刷新</a-button>
        <a-button type="primary" :loading="busy" @click="pick">{{ busy ? '上传中…' : '上传图片' }}</a-button>
      </a-space>
    </div>

    <input ref="fileEl" type="file" multiple accept="image/png,image/jpeg,image/webp" hidden @change="onFiles" />

    <a-spin :loading="loading" style="width: 100%">
      <div v-if="items.length" class="media-grid">
        <div v-for="it in items" :key="it.id" class="media-item">
          <a :href="it.url" target="_blank" rel="noreferrer">
            <img :src="it.url" :alt="it.name" loading="lazy" />
          </a>
          <div class="media-meta">
            <div class="media-name" :title="it.name">{{ it.name }}</div>
            <div class="row">
              <span>{{ fmtSize(it.size) }}</span>
              <span>·</span>
              <span>{{ it.created_at?.slice(0, 10) }}</span>
            </div>
            <div v-if="it.used_by?.length" class="used">
              <a-tag v-for="u in it.used_by" :key="u" size="small" color="arcoblue">{{ u }}</a-tag>
            </div>
            <div class="row">
              <a-button size="mini" @click="copy(it.url)">复制链接</a-button>
              <a-popconfirm content="删除后外链会失效，确定？" @ok="del(it)">
                <a-button size="mini" status="danger">删除</a-button>
              </a-popconfirm>
            </div>
          </div>
        </div>
      </div>
      <a-empty v-else description="还没有图片，先传一张开机图吧" />
    </a-spin>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api, fmtSize, uploadFile } from '../api'
import { copyText } from '../utils'

const items = ref([])
const loading = ref(false)
const busy = ref(false)
const fileEl = ref(null)

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/media')
    items.value = r.items || []
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function pick() {
  fileEl.value?.click()
}

async function onFiles(e) {
  const files = Array.from(e.target.files || [])
  e.target.value = ''
  if (!files.length) return
  busy.value = true
  let ok = 0
  for (const f of files) {
    if (f.size > 8 * 1024 * 1024) {
      Message.warning(`${f.name} 超过 8MB，跳过`)
      continue
    }
    try {
      await uploadFile('/api/admin/media', f)
      ok++
    } catch (err) {
      Message.error(`${f.name}：${err.message}`)
    }
  }
  busy.value = false
  if (ok) Message.success(`已上传 ${ok} 张`)
  load()
}

async function del(it) {
  try {
    await api(`/api/admin/media/${it.id}`, { method: 'DELETE' })
    Message.success('已删除')
    load()
  } catch (e) {
    Message.error(e.message)
  }
}

async function copy(url) {
  if (await copyText(url)) Message.success('链接已复制')
  else Message.warning('复制失败，点图片打开后手动复制')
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
  gap: 12px;
  flex-wrap: wrap;
}
.row {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}
.used {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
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
  .media-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }
  .media-item img {
    height: 110px;
  }
  .media-meta {
    padding: 8px 10px;
  }
}
</style>
