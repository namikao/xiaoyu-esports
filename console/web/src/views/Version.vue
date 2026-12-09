<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">版本更新</h2>
        <p class="xy-sub">
          App 启动时请求 <code>/api/v1/version</code>，版本码大于本机版本就提示更新；
          强制更新关不掉，点关闭会直接退出 App。
        </p>
      </div>
      <a-space wrap>
        <a-button :loading="loading" @click="load">刷新</a-button>
        <a-button type="primary" :loading="saving" @click="save">发布</a-button>
      </a-space>
    </div>

    <div class="grid">
      <section class="xy-card">
        <div class="card-title">更新包</div>
        <p class="xy-sub">上传到对象存储，链接会自动填到下面；同一份 APK 重复上传不会多占空间。</p>
        <div class="slot">
          <div v-if="form.apk_url" class="slot-body">
            <div class="ok">已上传</div>
            <a class="url" :href="form.apk_url" target="_blank" rel="noreferrer">{{ form.apk_url }}</a>
            <div class="xy-sub">{{ sizeText }}</div>
          </div>
          <a-empty v-else description="还没上传 APK" />
        </div>
        <input ref="fileEl" type="file" accept=".apk" hidden @change="upload" />
        <a-button long :loading="uploading" @click="fileEl && fileEl.click()">选择 APK 上传</a-button>
      </section>

      <section class="xy-card">
        <div class="card-title">版本信息</div>
        <a-form :model="form" layout="vertical" style="margin-top: 8px">
          <div class="two">
            <a-form-item label="版本名（显示给用户）">
              <a-input v-model="form.apk_version_name" placeholder="1.0.1" allow-clear />
            </a-form-item>
            <a-form-item label="版本码（必须比用户装的数字大）">
              <a-input-number v-model="form.apk_version_code" :min="1" :max="1000000" style="width: 100%" />
            </a-form-item>
          </div>
          <a-form-item label="强制更新">
            <a-space>
              <a-switch v-model="force" />
              <span class="xy-sub">{{ force ? '必须更新，关掉弹窗就退出 App' : '顶部横幅提示，用户可以关掉' }}</span>
            </a-space>
          </a-form-item>
          <a-form-item label="更新说明（可选）">
            <a-textarea v-model="form.apk_notes" :auto-size="{ minRows: 3, maxRows: 8 }" placeholder="这次改了什么" />
          </a-form-item>
        </a-form>
        <a-alert v-if="problem" type="warning">{{ problem }}</a-alert>
      </section>
    </div>

    <div class="xy-card preview">
      <div class="card-title">用户看到的样子</div>
      <div class="banner">
        <span>发现新版本 v{{ form.apk_version_name || '—' }}</span>
        <a-button size="mini" type="primary">立即更新</a-button>
      </div>
      <p class="xy-sub">不强制：顶部横幅；强制：整屏弹窗，点 X / 返回键退出 App。</p>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api, uploadFile } from '../api'

const form = reactive({
  apk_version_name: '',
  apk_version_code: null,
  apk_url: '',
  apk_notes: '',
})
const force = ref(false)
const loading = ref(false)
const saving = ref(false)
const uploading = ref(false)
const sizeText = ref('')
const fileEl = ref(null)

const problem = computed(() => {
  if (!form.apk_url) return ''
  if (!form.apk_version_code) return '还没填版本码，用户不会收到更新'
  return ''
})

async function load() {
  loading.value = true
  try {
    const kv = await api('/api/admin/config')
    form.apk_version_name = kv.apk_version_name || ''
    form.apk_version_code = Number(kv.apk_version_code) || null
    form.apk_url = kv.apk_url || ''
    form.apk_notes = kv.apk_notes || ''
    force.value = ['1', 'true', 'yes'].includes(String(kv.apk_force || '0'))
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

async function upload(e) {
  const file = e.target.files?.[0]
  e.target.value = ''
  if (!file) return
  uploading.value = true
  try {
    const r = await uploadFile('/api/admin/apk', file)
    form.apk_url = r.url
    sizeText.value = `${(r.size / 1024 / 1024).toFixed(1)} MB`
    Message.success('APK 已上传')
  } catch (err) {
    Message.error(err.message)
  } finally {
    uploading.value = false
  }
}

async function save() {
  if (!form.apk_url) return Message.warning('先上传 APK')
  if (!form.apk_version_code) return Message.warning('填一下版本码')
  if (!form.apk_version_name.trim()) return Message.warning('填一下版本名')
  saving.value = true
  try {
    await api('/api/admin/config', {
      method: 'PUT',
      body: JSON.stringify({
        items: {
          apk_version_name: form.apk_version_name.trim(),
          apk_version_code: String(form.apk_version_code),
          apk_force: force.value ? '1' : '0',
          apk_url: form.apk_url,
          apk_notes: form.apk_notes,
        },
      }),
    })
    Message.success('已发布，用户下次启动收到更新')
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
  gap: 12px;
  flex-wrap: wrap;
}
.grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 14px;
  align-items: start;
}
.card-title {
  font-weight: 700;
  font-size: 15px;
  margin-bottom: 6px;
}
.slot {
  border: 1px dashed rgba(120, 170, 255, 0.28);
  border-radius: 14px;
  min-height: 132px;
  display: grid;
  place-items: center;
  padding: 14px;
  margin: 12px 0;
  background: rgba(8, 13, 24, 0.6);
  text-align: center;
}
.ok {
  color: #3fd0ff;
  font-weight: 700;
  margin-bottom: 6px;
}
.url {
  display: block;
  font-size: 12px;
  word-break: break-all;
  color: var(--xy-sub);
  margin-bottom: 4px;
}
.two {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}
.banner {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  margin: 10px 0;
  padding: 10px 14px;
  border-radius: 12px;
  border: 1px solid rgba(47, 216, 255, 0.22);
  background: rgba(47, 216, 255, 0.08);
  font-size: 13px;
}
@media (max-width: 900px) {
  .grid,
  .two {
    grid-template-columns: 1fr;
  }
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
  .banner {
    flex-direction: column;
    align-items: stretch;
  }
  .banner .arco-btn {
    width: 100%;
  }
}
</style>
