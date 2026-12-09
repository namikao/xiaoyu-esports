<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">卡密管理</h2>
        <p class="xy-sub">
          按名称 / 项目分类管理抽奖卡密，一行一条批量导入。名称 + 项目组成一个<b>卡密池</b>，
          抽奖里卡密类奖品在这里选池。用户抽中后能看到「名称：内容」并一键复制。
        </p>
      </div>
      <a-space wrap>
        <a-button type="primary" @click="openCreate">新增卡密</a-button>
        <a-button :loading="loading" @click="load">刷新</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <div class="filters">
        <a-select
          v-model="project"
          class="f-project"
          placeholder="全部项目"
          allow-clear
          @change="search"
        >
          <a-option v-for="p in projects" :key="p" :value="p">{{ p }}</a-option>
        </a-select>
        <a-select v-model="status" class="f-status" @change="search">
          <a-option value="unused">未使用</a-option>
          <a-option value="used">已使用</a-option>
          <a-option value="all">全部</a-option>
        </a-select>
        <a-input
          v-model="q"
          class="f-q"
          placeholder="搜名称 / 项目 / 内容"
          allow-clear
          @press-enter="search"
          @clear="search"
        />
        <a-button :loading="loading" @click="search">筛选</a-button>
      </div>

      <a-table
        v-if="!isMobile"
        :data="rows"
        :loading="loading"
        :pagination="false"
        row-key="id"
        size="small"
        :scroll="{ x: 'max-content' }"
      >
        <template #columns>
          <a-table-column title="名称" :width="150">
            <template #cell="{ record }">{{ record.name || '—' }}</template>
          </a-table-column>
          <a-table-column title="项目" :width="130">
            <template #cell="{ record }">
              <a-tag v-if="record.project" size="small" color="arcoblue">{{ record.project }}</a-tag>
              <span v-else class="xy-sub">—</span>
            </template>
          </a-table-column>
          <a-table-column title="内容" :width="170">
            <template #cell="{ record }"><span class="code">{{ record.code_masked }}</span></template>
          </a-table-column>
          <a-table-column title="状态" :width="90">
            <template #cell="{ record }">
              <a-tag size="small" :color="record.used_by ? 'gray' : 'green'">
                {{ record.used_by ? '已使用' : '未使用' }}
              </a-tag>
            </template>
          </a-table-column>
          <a-table-column title="使用者" :width="150">
            <template #cell="{ record }">
              {{ record.used_by ? record.used_nick || '#' + record.used_by : '—' }}
            </template>
          </a-table-column>
          <a-table-column title="导入时间" data-index="created_at" :width="190">
            <template #cell="{ record }"><span class="nowrap">{{ record.created_at }}</span></template>
          </a-table-column>
          <a-table-column title="备注" :width="150">
            <template #cell="{ record }">
              <span class="xy-sub">{{ record.note || '—' }}</span>
            </template>
          </a-table-column>
          <a-table-column title="操作" :width="150" fixed="right">
            <template #cell="{ record }">
              <a-space :size="4">
                <a-button size="mini" @click="openEdit(record)">编辑</a-button>
                <a-popconfirm
                  :content="record.used_by ? '已发出去的卡密不能删' : '删除后不可恢复，确定？'"
                  :disabled="!!record.used_by"
                  @ok="remove(record)"
                >
                  <a-button size="mini" status="danger" :disabled="!!record.used_by">删除</a-button>
                </a-popconfirm>
              </a-space>
            </template>
          </a-table-column>
        </template>
      </a-table>

      <a-spin v-else :loading="loading">
        <div class="c-list">
          <div v-for="(record, i) in rows" :key="record.id" class="c-card" :style="{ animationDelay: i * 35 + 'ms' }">
            <div class="c-top">
              <div class="c-name">
                <div class="name">{{ record.name || '未命名卡密' }}</div>
                <div class="xy-sub">{{ record.code_masked }}</div>
              </div>
              <a-tag size="small" :color="record.used_by ? 'gray' : 'green'">
                {{ record.used_by ? '已使用' : '未使用' }}
              </a-tag>
            </div>
            <div class="c-meta">
              <a-tag v-if="record.project" size="small" color="arcoblue">{{ record.project }}</a-tag>
              <span class="xy-sub">{{ record.created_at }}</span>
            </div>
            <div v-if="record.used_by" class="xy-sub">
              使用者 · {{ record.used_nick || '#' + record.used_by }}
            </div>
            <div v-if="record.note" class="xy-sub">备注 · {{ record.note }}</div>
            <div class="c-acts">
              <a-button size="mini" @click="openEdit(record)">编辑</a-button>
              <a-popconfirm
                :content="record.used_by ? '已发出去的卡密不能删' : '删除后不可恢复，确定？'"
                :disabled="!!record.used_by"
                @ok="remove(record)"
              >
                <a-button size="mini" status="danger" :disabled="!!record.used_by">删除</a-button>
              </a-popconfirm>
            </div>
          </div>
          <a-empty v-if="!rows.length" description="没有卡密" />
        </div>
      </a-spin>

      <div class="pager">
        <a-pagination
          :total="total"
          :current="page"
          :page-size="pageSize"
          :page-size-options="[20, 50, 100]"
          :simple="isMobile"
          show-total
          show-jumper
          show-page-size
          @change="onPage"
          @page-size-change="onSize"
        />
      </div>
    </div>

    <a-modal
      v-model:visible="create.open"
      title="新增卡密"
      :fullscreen="isMobile"
      :ok-loading="saving"
      @ok="saveCreate"
    >
      <a-form :model="create" layout="vertical">
        <p class="xy-sub" style="margin-bottom: 10px">
          名称 + 项目 组成一个卡密池（例如 破晓天卡 / 破晓）；同名同项目的会追加进同一个池，
          抽奖奖品在「抽奖配置」里选这个池。
        </p>
        <a-form-item label="名称" required>
          <a-input v-model="create.name" :max-length="40" placeholder="例如 破晓天卡" />
        </a-form-item>
        <a-form-item label="项目 / 分类">
          <a-select
            v-model="create.project"
            v-model:input-value="create.projectInput"
            allow-create
            allow-clear
            :allow-search="{ retainInputValue: true }"
            placeholder="例如 破晓，也可以直接输入新项目"
          >
            <a-option v-for="p in projects" :key="p" :value="p">{{ p }}</a-option>
          </a-select>
        </a-form-item>
        <a-form-item label="备注">
          <a-input v-model="create.note" :max-length="200" placeholder="选填，例如 有效期至 2027-01" />
        </a-form-item>
        <a-form-item label="卡密内容（一行一条，空行和重复自动跳过）" required>
          <a-textarea
            v-model="create.lines"
            :auto-size="{ minRows: 8, maxRows: 18 }"
            placeholder="XY-AAAA-BBBB-CCCC&#10;XY-DDDD-EEEE-FFFF"
          />
        </a-form-item>
      </a-form>
    </a-modal>

    <a-modal
      v-model:visible="edit.open"
      title="编辑卡密"
      :fullscreen="isMobile"
      :ok-loading="saving"
      @ok="saveEdit"
    >
      <a-form :model="edit" layout="vertical">
        <a-form-item label="名称">
          <a-input v-model="edit.name" :max-length="40" />
        </a-form-item>
        <a-form-item label="项目 / 分类">
          <a-select
            v-model="edit.project"
            v-model:input-value="edit.projectInput"
            allow-create
            allow-clear
            :allow-search="{ retainInputValue: true }"
            placeholder="留空表示不分类"
          >
            <a-option v-for="p in projects" :key="p" :value="p">{{ p }}</a-option>
          </a-select>
        </a-form-item>
        <a-form-item label="备注">
          <a-input v-model="edit.note" :max-length="200" />
        </a-form-item>
        <p class="xy-sub">内容 {{ edit.code_masked }}（卡密内容不可修改）</p>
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

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const saving = ref(false)
const projects = ref([])

const project = ref('')
const status = ref('all')
const q = ref('')

const create = reactive({ open: false, name: '', project: '', projectInput: '', note: '', lines: '' })
const edit = reactive({ open: false, id: 0, name: '', project: '', projectInput: '', note: '', code_masked: '' })

async function loadProjects() {
  try {
    const r = await api('/api/admin/lottery/cards/projects')
    projects.value = r.items || []
  } catch (e) {
    Message.error(e.message)
  }
}

async function load() {
  loading.value = true
  try {
    const params = new URLSearchParams({ limit: pageSize.value, offset: (page.value - 1) * pageSize.value })
    if (project.value) params.set('project', project.value)
    if (status.value && status.value !== 'all') params.set('status', status.value)
    const kw = q.value.trim()
    if (kw) params.set('q', kw)
    const r = await api('/api/admin/lottery/cards?' + params.toString())
    rows.value = r.items || []
    total.value = r.total || 0
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function onPage(p) {
  page.value = p
  load()
}

function onSize(s) {
  pageSize.value = s
  page.value = 1
  load()
}

function openCreate() {
  Object.assign(create, { open: true, name: '', project: project.value || '', projectInput: '', note: '', lines: '' })
}

async function saveCreate() {
  if (!create.name.trim()) return Message.warning('名称不能为空')
  if (!create.lines.trim()) return Message.warning('先把卡密粘进来')
  // allow-create 手输未回车时 modelValue 还是空的，取输入框里的文本
  const proj = (create.projectInput || create.project || '').trim()
  saving.value = true
  try {
    const r = await api('/api/admin/lottery/cards', {
      method: 'POST',
      body: JSON.stringify({
        name: create.name.trim(),
        project: proj,
        note: create.note.trim(),
        lines: create.lines.split('\n'),
      }),
    })
    Message.success(`导入 ${r.added} 条${r.duplicated ? `，重复跳过 ${r.duplicated} 条` : ''}`)
    create.open = false
    loadProjects()
    search()
  } catch (e) {
    Message.error(e.message)
  } finally {
    saving.value = false
  }
}

function openEdit(record) {
  Object.assign(edit, {
    open: true,
    id: record.id,
    name: record.name || '',
    project: record.project || '',
    projectInput: '',
    note: record.note || '',
    code_masked: record.code_masked,
  })
}

async function saveEdit() {
  saving.value = true
  try {
    const proj = (edit.projectInput || edit.project || '').trim()
    await api(`/api/admin/lottery/cards/${edit.id}`, {
      method: 'PATCH',
      body: JSON.stringify({ name: edit.name.trim(), project: proj, note: edit.note.trim() }),
    })
    Message.success('已保存')
    edit.open = false
    loadProjects()
    load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    saving.value = false
  }
}

async function remove(record) {
  try {
    await api(`/api/admin/lottery/cards/${record.id}`, { method: 'DELETE' })
    Message.success('已删除')
    if (rows.value.length === 1 && page.value > 1) page.value -= 1
    load()
  } catch (e) {
    Message.error(e.message)
  }
}

onMounted(() => {
  mq.addEventListener('change', onMq)
  loadProjects()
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
  gap: 12px;
  flex-wrap: wrap;
}
.filters {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}
.f-project {
  width: 160px;
}
.f-status {
  width: 120px;
}
.f-q {
  width: 220px;
}
.code {
  font-family: var(--xy-mono, ui-monospace, monospace);
  letter-spacing: 0.5px;
}
.nowrap {
  white-space: nowrap;
}
.pager {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  margin-top: 14px;
}
.c-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.c-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  border-radius: 14px;
  border: 1px solid var(--xy-border);
  background:
    linear-gradient(160deg, rgba(46, 107, 255, 0.12), rgba(47, 216, 255, 0.04)),
    var(--xy-card);
  animation: c-in 0.3s ease backwards;
}
@keyframes c-in {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
}
.c-top {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}
.c-name {
  flex: 1;
  min-width: 0;
}
.c-name .name {
  font-weight: 600;
  word-break: break-word;
}
.c-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.c-acts {
  display: flex;
  gap: 8px;
}
.c-acts :deep(.arco-btn) {
  flex: 1;
}
@media (max-width: 768px) {
  .head {
    align-items: stretch;
  }
  .head > :deep(.arco-space) {
    width: 100%;
  }
  .head > :deep(.arco-space) :deep(.arco-space-item) {
    flex: 1;
  }
  .head > :deep(.arco-space) :deep(.arco-btn) {
    width: 100%;
  }
  .f-project,
  .f-status {
    flex: 1 1 120px;
    width: auto;
  }
  .f-q {
    flex: 1 1 100%;
    width: auto;
  }
  .pager {
    justify-content: center;
  }
}
@media (prefers-reduced-motion: reduce) {
  .c-card {
    animation: none;
  }
}
</style>
