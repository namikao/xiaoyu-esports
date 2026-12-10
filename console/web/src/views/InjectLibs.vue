<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">注入库 · SO</h2>
        <p class="xy-sub">
          上传各项目的共享库（.so），App 按 <b>项目</b> 拉列表、按版本下载。只收 64 位 arm64-v8a，
          上传后服务器会校验 ELF 头并记录 sha256。
        </p>
      </div>
      <a-space wrap>
        <a-button :loading="loading" @click="load">刷新</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <div class="proj">
        <span class="xy-sub">项目</span>
        <a-radio-group v-model="project" type="button" size="small" @change="onProject">
          <a-radio v-for="p in preset" :key="p" :value="p">{{ p }}</a-radio>
          <a-radio value="__manual__">手动输入</a-radio>
        </a-radio-group>
        <a-input
          v-if="project === '__manual__'"
          v-model="manualProject"
          class="f-manual"
          placeholder="填项目名，例如 破晓"
          allow-clear
        />
      </div>

      <div class="upload">
        <input ref="fileEl" type="file" accept=".so" hidden @change="onFile" />
        <a-button @click="fileEl?.click()">{{ file ? '重新选择' : '选择 .so 文件' }}</a-button>
        <span class="fname">{{ file ? `${file.name} · ${fmtSize(file.size)}` : '未选择文件' }}</span>
      </div>

      <a-form :model="form" layout="vertical" class="form">
        <a-form-item label="名称" required>
          <a-input v-model="form.name" placeholder="例如 自瞄 / 透视，默认用文件名" :max-length="80" />
        </a-form-item>
        <a-form-item label="版本" required>
          <a-input v-model="form.version" placeholder="例如 19.7.5" :max-length="40" />
        </a-form-item>
        <a-form-item label="version_code（必须大于 0）" required>
          <a-input-number v-model="form.version_code" :min="1" :precision="0" placeholder="例如 1975" />
        </a-form-item>
        <a-form-item label="入口函数（entry，可空）">
          <a-input v-model="form.entry" placeholder="例如 JNI_OnLoad" :max-length="120" />
        </a-form-item>
        <a-form-item label="备注（可空）">
          <a-input v-model="form.notes" :max-length="200" />
        </a-form-item>
      </a-form>

      <div class="submit">
        <a-button type="primary" :loading="uploading" @click="upload">上传</a-button>
        <a-progress
          v-if="uploading || progress > 0"
          class="bar"
          size="small"
          :percent="Math.round(progress * 100)"
        />
      </div>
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
          <a-table-column title="项目" :width="120">
            <template #cell="{ record }"><a-tag size="small" color="arcoblue">{{ record.project }}</a-tag></template>
          </a-table-column>
          <a-table-column title="名称" :width="150" ellipsis>
            <template #cell="{ record }">{{ record.name }}</template>
          </a-table-column>
          <a-table-column title="版本" :width="120">
            <template #cell="{ record }">
              <span class="nowrap">{{ record.version }} · {{ record.version_code }}</span>
            </template>
          </a-table-column>
          <a-table-column title="ABI" data-index="abi" :width="110" />
          <a-table-column title="大小" :width="100">
            <template #cell="{ record }">
              <span class="xy-sub">{{ fmtSize(record.size) }}</span>
              <a-tag v-if="record.missing" size="small" color="red">文件丢失</a-tag>
            </template>
          </a-table-column>
          <a-table-column title="sha256" :width="120">
            <template #cell="{ record }"><span class="code">{{ record.sha256.slice(0, 8) }}</span></template>
          </a-table-column>
          <a-table-column title="启停" :width="80">
            <template #cell="{ record }">
              <a-switch
                size="small"
                :model-value="record.enabled === 1"
                :loading="togglingId === record.id"
                @change="(v) => toggle(record, v)"
              />
            </template>
          </a-table-column>
          <a-table-column title="上传时间" data-index="created_at" :width="180">
            <template #cell="{ record }"><span class="nowrap">{{ record.created_at }}</span></template>
          </a-table-column>
          <a-table-column title="操作" :width="80" fixed="right">
            <template #cell="{ record }">
              <a-popconfirm content="删除后 App 就下不到了，确定？" @ok="del(record)">
                <a-button size="mini" status="danger">删除</a-button>
              </a-popconfirm>
            </template>
          </a-table-column>
        </template>
      </a-table>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api, fmtSize, uploadWithProgress } from '../api'

const preset = ['小雨电竞', '破晓', 'Aevum']
const project = ref(preset[0])
const manualProject = ref('')
const items = ref([])
const loading = ref(false)
const uploading = ref(false)
const progress = ref(0)
const fileEl = ref(null)
const file = ref(null)
const togglingId = ref(0)
const form = reactive({ name: '', version: '', version_code: null, entry: '', notes: '' })

const projectName = () => (project.value === '__manual__' ? manualProject.value.trim() : project.value)

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/inject/libs')
    items.value = r.items || []
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function onProject() {
  if (project.value !== '__manual__') manualProject.value = ''
}

function onFile(e) {
  file.value = e.target.files?.[0] || null
  e.target.value = ''
  if (file.value) {
    const base = file.value.name.replace(/\.so$/i, '')
    if (!form.name.trim()) form.name = base
    if (!form.version.trim()) form.version = base
  }
}

async function upload() {
  if (!file.value) return Message.warning('先选一个 .so 文件')
  if (!projectName()) return Message.warning('项目不能为空')
  if (!form.name.trim()) return Message.warning('名称不能为空')
  if (!form.version.trim()) return Message.warning('版本不能为空')
  if (!(form.version_code > 0)) return Message.warning('version_code 必须大于 0')

  const fd = new FormData()
  fd.append('project', projectName())
  fd.append('name', form.name.trim())
  fd.append('version', form.version.trim())
  fd.append('version_code', String(Number(form.version_code)))
  fd.append('entry', form.entry.trim())
  fd.append('notes', form.notes.trim())
  fd.append('file', file.value)

  uploading.value = true
  progress.value = 0
  try {
    const r = await uploadWithProgress('/api/admin/inject/libs', fd, (p) => (progress.value = p))
    progress.value = 1
    Message.success(`已上传 · sha256 ${String(r.sha256).slice(0, 8)}`)
    file.value = null
    form.name = ''
    form.version = ''
    form.version_code = null
    form.entry = ''
    form.notes = ''
    load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    uploading.value = false
    setTimeout(() => (progress.value = 0), 1500)
  }
}

async function toggle(rec, enabled) {
  togglingId.value = rec.id
  try {
    await api(`/api/admin/inject/libs/${rec.id}`, {
      method: 'PUT',
      body: JSON.stringify({ enabled }),
    })
    rec.enabled = enabled ? 1 : 0
  } catch (e) {
    Message.error(e.message)
  } finally {
    togglingId.value = 0
  }
}

async function del(rec) {
  try {
    await api(`/api/admin/inject/libs/${rec.id}`, { method: 'DELETE' })
    Message.success('已删除')
    load()
  } catch (e) {
    Message.error(e.message)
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
.proj {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}
.f-manual {
  width: 200px;
}
.upload {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}
.fname {
  color: var(--xy-sub);
  font-size: 12px;
  word-break: break-all;
}
.form {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 0 14px;
}
.submit {
  display: flex;
  align-items: center;
  gap: 14px;
}
.bar {
  flex: 1;
  min-width: 140px;
}
.nowrap {
  white-space: nowrap;
}
/* 全局 style.css 把 td 背景设成全透明，固定列横向滚动时下层内容会透出来 */
:deep(.arco-table-col-fixed-right) {
  background: #111827 !important;
}
@media (max-width: 768px) {
  .head {
    align-items: stretch;
  }
  .form {
    grid-template-columns: 1fr;
  }
  .submit {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
