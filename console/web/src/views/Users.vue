<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">用户管理</h2>
        <p class="xy-sub">
          搜索账号、改昵称 / 积分 / 抽奖券，封禁后无法登录（已登录的令牌同时失效），也可重置密码或删除账号。
        </p>
      </div>
      <a-space wrap>
        <a-input
          v-model="q"
          placeholder="搜邮箱 / 昵称"
          allow-clear
          style="width: 220px"
          @press-enter="search"
          @clear="search"
        />
        <a-button type="primary" :loading="loading" @click="search">搜索</a-button>
        <a-button :loading="loading" @click="load">刷新</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <a-table
        :data="rows"
        :loading="loading"
        :pagination="false"
        row-key="id"
        size="small"
        :scroll="{ x: 'max-content' }"
      >
        <template #columns>
          <a-table-column title="头像" :width="66">
            <template #cell="{ record }">
              <img v-if="record.avatar" :src="record.avatar" class="av" alt="" />
              <div v-else class="av av-ph">{{ (record.nick || '?').slice(0, 1) }}</div>
            </template>
          </a-table-column>
          <a-table-column title="用户" :width="230">
            <template #cell="{ record }">
              <div class="nick">{{ record.nick }}</div>
              <div class="xy-sub">{{ record.email }} · #{{ record.id }}</div>
            </template>
          </a-table-column>
          <a-table-column title="积分" :width="90">
            <template #cell="{ record }"><span class="num">{{ record.points }}</span></template>
          </a-table-column>
          <a-table-column title="抽奖券" :width="90">
            <template #cell="{ record }"><span class="num">{{ record.tickets }}</span></template>
          </a-table-column>
          <a-table-column title="状态" :width="150">
            <template #cell="{ record }">
              <a-space :size="4" wrap>
                <a-tag v-if="record.banned" size="small" color="red">已封禁</a-tag>
                <a-tag v-else size="small" color="green">正常</a-tag>
                <a-tag v-if="record.is_agent" size="small" color="arcoblue">客服</a-tag>
              </a-space>
            </template>
          </a-table-column>
          <a-table-column title="最后在线" data-index="last_seen" :width="165" />
          <a-table-column title="注册时间" data-index="created_at" :width="165" />
          <a-table-column title="操作" :width="250" fixed="right">
            <template #cell="{ record }">
              <a-space :size="4" wrap>
                <a-button size="mini" @click="openEdit(record)">编辑</a-button>
                <a-button size="mini" @click="openReset(record)">重置密码</a-button>
                <a-button
                  size="mini"
                  :status="record.banned ? 'success' : 'warning'"
                  :loading="busyId === record.id"
                  @click="toggleBan(record)"
                >
                  {{ record.banned ? '解封' : '封禁' }}
                </a-button>
                <a-popconfirm content="删除后不可恢复，确定？" @ok="removeUser(record)">
                  <a-button size="mini" status="danger" :loading="busyId === record.id">删除</a-button>
                </a-popconfirm>
              </a-space>
            </template>
          </a-table-column>
        </template>
      </a-table>

      <div class="pager">
        <a-pagination
          v-model:current="page"
          v-model:page-size="pageSize"
          :total="total"
          show-total
          show-jumper
          :page-size-options="[20, 50]"
          @change="load"
        />
      </div>
      <a-empty v-if="!rows.length && !loading" description="没搜到用户" />
    </div>

    <a-modal v-model:visible="edit.open" title="编辑用户" :ok-loading="saving" @before-ok="saveEdit">
      <a-form :model="edit.form" layout="vertical">
        <a-form-item label="昵称">
          <a-input v-model="edit.form.nick" :max-length="16" show-word-limit placeholder="留空显示邮箱前缀" />
        </a-form-item>
        <a-form-item label="积分">
          <a-input-number v-model="edit.form.points" :min="0" :max="99999999" style="width: 100%" />
        </a-form-item>
        <a-form-item label="抽奖券">
          <a-input-number v-model="edit.form.tickets" :min="0" :max="99999999" style="width: 100%" />
        </a-form-item>
        <a-form-item label="封禁账号">
          <a-switch v-model="edit.form.banned" />
          <span class="xy-sub" style="margin-left: 8px">封禁后立即无法登录</span>
        </a-form-item>
      </a-form>
    </a-modal>

    <a-modal
      v-model:visible="reset.open"
      title="重置密码"
      :ok-loading="saving"
      @before-ok="saveReset"
    >
      <p class="xy-sub" style="margin-bottom: 10px">
        为 <b>{{ reset.user && reset.user.nick }}</b>（{{ reset.user && reset.user.email }}）设置新密码。
      </p>
      <a-input-password v-model="reset.password" placeholder="至少 6 位" allow-clear />
    </a-modal>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const q = ref('')
const loading = ref(false)
const saving = ref(false)
const busyId = ref(0)

const edit = reactive({ open: false, user: null, form: { nick: '', points: 0, tickets: 0, banned: false } })
const reset = reactive({ open: false, user: null, password: '' })

async function load() {
  loading.value = true
  try {
    const params = new URLSearchParams({ limit: pageSize.value, offset: (page.value - 1) * pageSize.value })
    const kw = q.value.trim()
    if (kw) params.set('q', kw)
    const r = await api('/api/admin/users?' + params.toString())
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

function openEdit(rec) {
  edit.user = rec
  edit.form = { nick: rec.nick, points: rec.points, tickets: rec.tickets, banned: rec.banned }
  edit.open = true
}

async function saveEdit(done) {
  saving.value = true
  try {
    await api(`/api/admin/users/${edit.user.id}`, {
      method: 'PATCH',
      body: JSON.stringify({
        nick: edit.form.nick.trim(),
        points: Number(edit.form.points) || 0,
        tickets: Number(edit.form.tickets) || 0,
        banned: !!edit.form.banned,
      }),
    })
    Message.success('已保存')
    done(true)
    load()
  } catch (e) {
    Message.error(e.message)
    done(false)
  } finally {
    saving.value = false
  }
}

function openReset(rec) {
  reset.user = rec
  reset.password = ''
  reset.open = true
}

async function saveReset(done) {
  if (reset.password.length < 6) {
    Message.warning('密码至少 6 位')
    done(false)
    return
  }
  saving.value = true
  try {
    await api(`/api/admin/users/${reset.user.id}/reset_password`, {
      method: 'POST',
      body: JSON.stringify({ password: reset.password }),
    })
    Message.success('密码已重置')
    done(true)
  } catch (e) {
    Message.error(e.message)
    done(false)
  } finally {
    saving.value = false
  }
}

async function toggleBan(rec) {
  busyId.value = rec.id
  try {
    await api(`/api/admin/users/${rec.id}`, {
      method: 'PATCH',
      body: JSON.stringify({ banned: !rec.banned }),
    })
    rec.banned = !rec.banned
    Message.success(rec.banned ? `已封禁 ${rec.nick}` : `已解封 ${rec.nick}`)
  } catch (e) {
    Message.error(e.message)
  } finally {
    busyId.value = 0
  }
}

async function removeUser(rec) {
  busyId.value = rec.id
  try {
    await api(`/api/admin/users/${rec.id}`, { method: 'DELETE' })
    Message.success('已删除')
    if (rows.value.length === 1 && page.value > 1) page.value -= 1
    load()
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
  width: 36px;
  height: 36px;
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
.num {
  font-variant-numeric: tabular-nums;
}
.xy-sub {
  word-break: break-word;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
  overflow-x: auto;
}
@media (max-width: 768px) {
  .head {
    align-items: stretch;
  }
  .head > .arco-space {
    width: 100%;
  }
  .head > .arco-space :deep(.arco-input-wrapper) {
    flex: 1;
  }
  .pager {
    justify-content: flex-start;
  }
}
</style>
