<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">用户管理</h2>
        <p class="xy-sub">
          搜索账号、改昵称 / 积分 / 抽奖券，封禁后无法登录（已登录的令牌同时失效），也可重置密码或删除账号。
        </p>
      </div>
      <div class="tools">
        <a-input
          v-model="q"
          class="q-input"
          placeholder="搜邮箱 / 昵称"
          allow-clear
          @press-enter="search"
          @clear="search"
        />
        <a-button type="primary" :loading="loading" @click="search">搜索</a-button>
        <a-button :loading="loading" @click="load">刷新</a-button>
      </div>
    </div>

    <div class="xy-card profile-card">
      <div class="card-title">个人资料</div>
      <p class="xy-sub">
        控制 App 里用户能不能自己改昵称 / 头像。候选头像一行一个链接，App 从
        <code>/api/v1/config</code> 读；留空就只允许用户自己上传。
      </p>
      <a-space direction="vertical" style="width: 100%; margin-top: 8px">
        <a-space>
          <a-switch v-model="profile.nickEdit" />
          <span>允许用户自助改昵称</span>
        </a-space>
        <a-space>
          <a-switch v-model="profile.avatarEdit" />
          <span>允许用户自助改头像</span>
        </a-space>
        <a-textarea
          v-model="profile.presets"
          placeholder="https://.../a.png（一行一个）"
          :auto-size="{ minRows: 3, maxRows: 8 }"
        />
        <a-button type="primary" :loading="profileSaving" @click="saveProfile">保存资料设置</a-button>
      </a-space>
    </div>

    <div class="xy-card">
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
          <a-table-column title="在线" :width="80">
            <template #cell="{ record }">
              <a-tooltip content="App 打开时每 45 秒上报一次心跳，90 秒内有心跳才算在线">
                <a-tag :color="record.online ? 'green' : 'gray'" size="small">
                  {{ record.online ? '在线' : '离线' }}
                </a-tag>
              </a-tooltip>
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

      <a-spin v-else :loading="loading">
        <div class="u-list">
          <div
            v-for="(record, i) in rows"
            :key="record.id"
            class="u-card"
            :style="{ animationDelay: i * 40 + 'ms' }"
          >
            <div class="u-top">
              <img v-if="record.avatar" :src="record.avatar" class="av" alt="" />
              <div v-else class="av av-ph">{{ (record.nick || '?').slice(0, 1) }}</div>
              <div class="u-id">
                <div class="nick">{{ record.nick }}</div>
                <div class="u-mail">{{ record.email }}</div>
              </div>
              <a-tag size="small" :color="record.online ? 'green' : 'gray'">
                {{ record.online ? '在线' : '离线' }}
              </a-tag>
              <a-tag size="small" :color="record.banned ? 'red' : 'green'">
                {{ record.banned ? '已封禁' : '正常' }}
              </a-tag>
            </div>
            <div class="u-stats">
              <div class="u-stat">
                <span class="u-k">积分</span>
                <span class="u-val num">{{ record.points }}</span>
              </div>
              <div class="u-stat">
                <span class="u-k">抽奖券</span>
                <span class="u-val num">{{ record.tickets }}</span>
              </div>
            </div>
            <div class="u-seen">最后在线 · {{ fromNow(record.last_seen) }}</div>
            <div class="u-acts">
              <a-button size="mini" @click="openEdit(record)">编辑</a-button>
              <a-button
                size="mini"
                :status="record.banned ? 'success' : 'warning'"
                :loading="busyId === record.id"
                @click="toggleBan(record)"
              >
                {{ record.banned ? '解封' : '封禁' }}
              </a-button>
              <a-button size="mini" @click="openReset(record)">重置密码</a-button>
              <a-popconfirm content="删除后不可恢复，确定？" @ok="removeUser(record)">
                <a-button size="mini" status="danger" :loading="busyId === record.id">删除</a-button>
              </a-popconfirm>
            </div>
          </div>
        </div>
      </a-spin>

      <div class="pager">
        <a-pagination
          v-model:current="page"
          v-model:page-size="pageSize"
          :total="total"
          :simple="isMobile"
          show-total
          show-jumper
          :page-size-options="[20, 50]"
          @change="load"
        />
      </div>
      <a-empty v-if="!rows.length && !loading" description="没搜到用户" />
    </div>

    <a-modal
      v-model:visible="edit.open"
      title="编辑用户"
      :fullscreen="isMobile"
      :ok-loading="saving"
      @before-ok="saveEdit"
    >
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
const q = ref('')
const loading = ref(false)
const saving = ref(false)
const busyId = ref(0)

const profile = reactive({ nickEdit: true, avatarEdit: true, presets: '' })
const profileSaving = ref(false)

const offValues = ['0', 'false', 'off', 'no']

async function loadProfile() {
  try {
    const kv = await api('/api/admin/config')
    profile.nickEdit = !offValues.includes(String(kv.profile_nick_edit ?? '1').toLowerCase())
    profile.avatarEdit = !offValues.includes(String(kv.profile_avatar_edit ?? '1').toLowerCase())
    profile.presets = kv.avatar_presets || ''
  } catch (e) {
    Message.error(e.message)
  }
}

async function saveProfile() {
  profileSaving.value = true
  try {
    const items = {
      profile_nick_edit: profile.nickEdit ? '1' : '0',
      profile_avatar_edit: profile.avatarEdit ? '1' : '0',
      avatar_presets: profile.presets.trim(),
    }
    await api('/api/admin/config', { method: 'PUT', body: JSON.stringify({ items }) })
    Message.success('资料设置已保存')
  } catch (e) {
    Message.error(e.message)
  } finally {
    profileSaving.value = false
  }
}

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

// 后端时间是 "YYYY-MM-DD HH:mm:ss"（CST），Safari 不认空格分隔，换成 T
function fromNow(s) {
  if (!s) return '—'
  const t = new Date(String(s).replace(' ', 'T')).getTime()
  if (Number.isNaN(t)) return s
  const sec = Math.max(0, (Date.now() - t) / 1000)
  if (sec < 60) return '刚刚'
  if (sec < 3600) return `${Math.floor(sec / 60)} 分钟前`
  if (sec < 86400) return `${Math.floor(sec / 3600)} 小时前`
  if (sec < 86400 * 30) return `${Math.floor(sec / 86400)} 天前`
  return s
}

onMounted(() => {
  mq.addEventListener('change', onMq)
  load()
  loadProfile()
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
.tools {
  display: flex;
  align-items: center;
  gap: 8px;
}
.q-input {
  width: 220px;
}
.u-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.u-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
  border-radius: 14px;
  border: 1px solid var(--xy-border);
  background:
    linear-gradient(160deg, rgba(46, 107, 255, 0.12), rgba(47, 216, 255, 0.04)),
    var(--xy-card);
  animation: u-in 0.32s ease backwards;
  transition: transform 0.15s ease;
}
.u-card:active {
  transform: scale(0.985);
}
@keyframes u-in {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
}
.u-top {
  display: flex;
  align-items: center;
  gap: 10px;
}
.u-id {
  flex: 1;
  min-width: 0;
}
.u-mail {
  color: var(--xy-sub);
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.u-stats {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.u-stat {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 8px 10px;
  border-radius: 10px;
  border: 1px solid var(--xy-border);
  background: rgba(8, 13, 24, 0.55);
}
.u-k {
  color: var(--xy-sub);
  font-size: 12px;
}
.u-val {
  font-weight: 700;
  font-size: 16px;
}
.u-seen {
  color: var(--xy-sub);
  font-size: 12px;
}
.u-acts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.u-acts :deep(.arco-btn) {
  flex: 1 1 auto;
}
@media (max-width: 768px) {
  .head {
    align-items: stretch;
  }
  .tools {
    width: 100%;
    flex-wrap: wrap;
  }
  .q-input {
    flex: 1 1 100%;
  }
  .tools > :deep(.arco-btn) {
    flex: 1;
  }
  .xy-card {
    padding: 12px;
  }
  .pager {
    justify-content: flex-start;
  }
}
@media (prefers-reduced-motion: reduce) {
  .u-card {
    animation: none;
  }
}
</style>
