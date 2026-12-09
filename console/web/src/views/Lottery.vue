<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">抽奖配置</h2>
        <p class="xy-sub">
          免费盘扣积分，收费盘扣抽奖券；扇区大小按权重计算，点扇区或列表行直接编辑奖品。
        </p>
      </div>
      <a-space wrap>
        <a-button @click="$router.push('/lottery-logs')">抽奖记录</a-button>
        <a-button @click="load">刷新</a-button>
        <a-button type="primary" @click="openCreate">新增奖品</a-button>
      </a-space>
    </div>

    <div class="xy-card mode-card">
      <a-tabs v-model:active-key="mode" type="rounded" @change="load">
        <a-tab-pane key="free" title="免费盘 · 积分" />
        <a-tab-pane key="paid" title="收费盘 · 抽奖券" />
        <a-tab-pane key="scratch" title="刮刮乐 · 抽奖券" />
        <a-tab-pane key="box" title="潮玩盲盒 · 抽奖券" />
      </a-tabs>
    </div>

    <div class="workbench">
      <div class="xy-card wheel-card">
        <div class="section-head">
          <div>
            <div class="card-title">转盘预览</div>
            <div class="xy-sub">{{ isWheel ? '权重越大，扇区越大；点扇区编辑' : poolLabel + ' 的奖品池' }}</div>
          </div>
          <a-tag color="arcoblue">{{ prizes.length }} 个奖品</a-tag>
        </div>

        <div v-if="isWheel" class="wheel-wrap">
          <svg v-if="segments.length" class="wheel" viewBox="0 0 200 200" role="img" aria-label="奖品转盘">
            <circle cx="100" cy="100" r="96" fill="#0b1220" stroke="rgba(255,255,255,.18)" stroke-width="2" />
            <g
              v-for="seg in segments"
              :key="seg.p.id"
              class="seg"
              @click="openEdit(seg.p)"
            >
              <path :d="seg.d" :fill="seg.color" stroke="#0b1220" stroke-width="1.2" />
              <text
                :x="seg.tx"
                :y="seg.ty"
                :transform="`rotate(${seg.mid + 90} ${seg.tx} ${seg.ty})`"
                text-anchor="middle"
                dominant-baseline="middle"
                fill="#111827"
                font-size="6.2"
                font-weight="700"
                pointer-events="none"
              >{{ shortName(seg.p.name) }}</text>
              <text
                :x="seg.wx"
                :y="seg.wy"
                :transform="`rotate(${seg.mid + 90} ${seg.wx} ${seg.wy})`"
                text-anchor="middle"
                dominant-baseline="middle"
                fill="rgba(17,24,39,.66)"
                font-size="4.6"
                pointer-events="none"
              >权重 {{ seg.p.weight }}</text>
            </g>
            <circle cx="100" cy="100" r="30" fill="#111827" stroke="rgba(255,255,255,.24)" stroke-width="2" />
            <text x="100" y="96" text-anchor="middle" fill="#fff" font-size="9" font-weight="700">{{ modeLabel }}</text>
            <text x="100" y="108" text-anchor="middle" fill="rgba(255,255,255,.55)" font-size="5.4">点扇区编辑</text>
          </svg>
          <a-empty v-else description="这个盘还没有启用的奖品" />
        </div>

        <div v-else class="pool-preview">
          <div class="pool-orb">{{ mode === 'scratch' ? '刮' : '盒' }}</div>
          <div class="pool-title">{{ poolLabel }}</div>
          <p class="xy-sub">{{ prizes.length }} 个奖品 · 总权重 {{ totalWeight }}</p>
          <a-button type="primary" @click="openCreate">往这个池里加奖品</a-button>
        </div>

        <div v-if="isWheel && prizes.length" class="wheel-legend">
          <span v-for="seg in segments" :key="seg.p.id">
            <i :style="{ background: seg.color }" />{{ seg.p.name }}
          </span>
        </div>
      </div>

      <div class="xy-card list-card">
        <div class="section-head">
          <div>
            <div class="card-title">奖品列表</div>
            <div class="xy-sub">点「编辑」可以改名称、类型、权重、库存</div>
          </div>
        </div>
        <a-table
          :data="prizes"
          :loading="loading"
          :pagination="false"
          row-key="id"
          size="small"
          :scroll="{ x: 'max-content' }"
        >
          <template #columns>
            <a-table-column title="奖品" data-index="name" :width="180" />
            <a-table-column title="类型" :width="100">
              <template #cell="{ record }">
                <a-tag size="small" :color="kindColor(record.kind)">{{ kindText(record.kind) }}</a-tag>
              </template>
            </a-table-column>
            <a-table-column title="数值 / 库存" :width="150">
              <template #cell="{ record }">
                <template v-if="record.kind === 'card'">
                  <span class="xy-sub">{{ record.card_unused ?? 0 }} 未用 / {{ record.card_used ?? 0 }} 已发</span>
                </template>
                <template v-else>{{ record.value }}</template>
              </template>
            </a-table-column>
            <a-table-column title="权重" data-index="weight" :width="80" />
            <a-table-column title="启用" :width="80">
              <template #cell="{ record }">
                <a-switch :model-value="!!record.enabled" @change="(v) => toggle(record, !!v)" />
              </template>
            </a-table-column>
            <a-table-column title="操作" :width="210" fixed="right">
              <template #cell="{ record }">
                <a-button v-if="record.kind === 'card'" size="mini" @click="openCards(record)">导入卡密</a-button>
                <a-button size="mini" style="margin-left: 6px" @click="openEdit(record)">编辑</a-button>
                <a-popconfirm content="删除这个奖品？" @ok="del(record)">
                  <a-button size="mini" status="danger" style="margin-left: 6px">删除</a-button>
                </a-popconfirm>
              </template>
            </a-table-column>
          </template>
        </a-table>
      </div>
    </div>

    <div class="xy-card grant-card">
      <div class="section-head">
        <div>
          <div class="card-title">发积分 / 抽奖券</div>
          <div class="xy-sub">按 QQ 号或昵称搜用户，正数发放，负数扣回（不会低于 0）。</div>
        </div>
      </div>
      <a-space wrap>
        <a-input v-model="q" placeholder="QQ号 / 昵称" allow-clear style="width: 220px" @press-enter="searchUser" />
        <a-button :loading="searching" @click="searchUser">搜索</a-button>
      </a-space>
      <a-select v-if="found.length" v-model="targetId" style="width: 100%; margin-top: 10px" placeholder="选择用户">
        <a-option v-for="u in found" :key="u.id" :value="u.id">
          {{ u.nick }} · {{ u.email }}（积分 {{ u.points }} / 券 {{ u.tickets }}）
        </a-option>
      </a-select>
      <div class="two" style="margin-top: 10px">
        <a-input-number v-model="grantPoints" placeholder="积分 +" style="width: 100%" />
        <a-input-number v-model="grantTickets" placeholder="抽奖券 +" style="width: 100%" />
      </div>
      <a-button type="primary" long style="margin-top: 10px" :loading="granting" @click="grant">发放</a-button>
    </div>

    <a-modal
      v-model:visible="cardVisible"
      title="导入卡密"
      :fullscreen="isMobile"
      @ok="importCards"
      :ok-loading="cardSaving"
    >
      <p class="xy-sub" style="margin-bottom: 10px">
        {{ cardTarget && cardTarget.name }}：一行一条，空白和重复的会自动跳过
      </p>
      <a-textarea v-model="cardText" :auto-size="{ minRows: 8, maxRows: 18 }" placeholder="ABCD-1234-EFGH" />
      <p class="xy-sub" style="margin-top: 8px">当前未用 {{ (cardTarget && cardTarget.card_unused) || 0 }} 条</p>
    </a-modal>

    <a-modal
      v-model:visible="visible"
      :title="form.id ? '编辑奖品' : '新增奖品'"
      :fullscreen="isMobile"
      @ok="save"
      :ok-loading="saving"
    >
      <a-form :model="form" layout="vertical">
        <a-form-item label="转盘 / 奖池">
          <a-radio-group v-model="form.mode">
            <a-radio value="free">免费盘（积分）</a-radio>
            <a-radio value="paid">收费盘（抽奖券）</a-radio>
            <a-radio value="scratch">刮刮乐（抽奖券）</a-radio>
            <a-radio value="box">潮玩盲盒（抽奖券）</a-radio>
          </a-radio-group>
        </a-form-item>
        <a-form-item label="奖品名称" required>
          <a-input v-model="form.name" :max-length="40" placeholder="例如 10 积分 / 实物周边" />
        </a-form-item>
        <div class="two">
          <a-form-item label="类型">
            <a-select v-model="form.kind">
              <a-option value="none">谢谢参与</a-option>
              <a-option value="points">送积分</a-option>
              <a-option value="tickets">送抽奖券</a-option>
              <a-option value="card">卡密</a-option>
              <a-option value="physical">实物 / 人工发</a-option>
            </a-select>
          </a-form-item>
          <a-form-item v-if="form.kind !== 'card'" label="数值（积分/券数量）">
            <a-input-number v-model="form.value" :min="0" :max="1000000" style="width: 100%" />
          </a-form-item>
        </div>
        <a-form-item v-if="form.kind === 'card'" label="卡密（一行一条，空行和重复自动跳过）">
          <a-textarea v-model="cardInput" :auto-size="{ minRows: 6, maxRows: 12 }" placeholder="ABCD-1234-EFGH" />
        </a-form-item>
        <div class="two">
          <a-form-item label="权重（越大越容易中）">
            <a-input-number v-model="form.weight" :min="1" :max="1000000" style="width: 100%" />
          </a-form-item>
          <a-form-item label="排序">
            <a-input-number v-model="form.sort_order" :min="0" :max="9999" style="width: 100%" />
          </a-form-item>
        </div>
        <a-space size="large" wrap>
          <a-switch v-model="form.enabled" /><span style="margin-left: 6px">启用</span>
          <a-switch :model-value="!!form.is_hidden" @change="(v) => (form.is_hidden = v ? 1 : 0)" />
          <span>隐藏款（盲盒里概率很低的那种）</span>
        </a-space>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const mq = window.matchMedia('(max-width: 768px)')
const isMobile = ref(mq.matches)
const onMq = (e) => (isMobile.value = e.matches)

const mode = ref('free')
const prizes = ref([])
const loading = ref(false)
const visible = ref(false)
const saving = ref(false)

const q = ref('')
const searching = ref(false)
const found = ref([])
const targetId = ref(null)
const grantPoints = ref(null)
const grantTickets = ref(null)
const granting = ref(false)

const cardVisible = ref(false)
const cardSaving = ref(false)
const cardTarget = ref(null)
const cardText = ref('')
const cardInput = ref('')

const modeLabels = { free: '免费盘', paid: '收费盘', scratch: '刮刮乐', box: '潮玩盲盒' }
const modeLabel = computed(() => modeLabels[mode.value] || '转盘')
const poolLabel = computed(() => modeLabels[mode.value] || '奖池')
const isWheel = computed(() => mode.value === 'free' || mode.value === 'paid')
const totalWeight = computed(() => prizes.value.reduce((n, p) => n + Math.max(1, Number(p.weight) || 1), 0))

const palette = ['#8B6CFF', '#3FD0FF', '#FF6FB6', '#FFB25E', '#57E0B8', '#FF8FA3', '#49C6FF', '#B18CFF']

const segments = computed(() => {
  const rows = prizes.value.filter((p) => !!p.enabled)
  const total = rows.reduce((n, p) => n + Math.max(1, Number(p.weight) || 1), 0)
  if (!rows.length || !total) return []
  let angle = -90
  return rows.map((p, i) => {
    const sweep = (Math.max(1, Number(p.weight) || 1) / total) * 360
    const start = angle
    angle += sweep
    const mid = start + sweep / 2
    return {
      p,
      color: palette[i % palette.length],
      d: rows.length === 1
        ? 'M 100 100 m -94,0 a 94,94 0 1,0 188,0 a 94,94 0 1,0 -188,0'
        : arcPath(start, sweep),
      mid,
      tx: polar(60, mid).x,
      ty: polar(60, mid).y,
      wx: polar(80, mid).x,
      wy: polar(80, mid).y,
    }
  })
})

function polar(r, deg) {
  const a = (deg * Math.PI) / 180
  return { x: 100 + r * Math.cos(a), y: 100 + r * Math.sin(a) }
}
function arcPath(start, sweep) {
  const r = 94
  const s = polar(r, start)
  const e = polar(r, start + sweep)
  const large = sweep > 180 ? 1 : 0
  return `M 100 100 L ${s.x.toFixed(2)} ${s.y.toFixed(2)} A ${r} ${r} 0 ${large} 1 ${e.x.toFixed(2)} ${e.y.toFixed(2)} Z`
}
function shortName(name) {
  const s = String(name || '')
  return s.length > 7 ? s.slice(0, 7) + '…' : s
}

const empty = { id: 0, mode: 'free', name: '', kind: 'points', value: 10, weight: 10, enabled: true, sort_order: 0, is_hidden: 0 }
const form = reactive({ ...empty })

function kindText(k) {
  return { none: '谢谢参与', points: '积分', tickets: '抽奖券', physical: '实物', card: '卡密' }[k] || k
}
function kindColor(k) {
  return { none: 'gray', points: 'arcoblue', tickets: 'green', physical: 'orange', card: 'gold' }[k] || 'gray'
}

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/lottery/prizes')
    prizes.value = (r.items || []).filter((p) => p.mode === mode.value)
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, empty, { mode: mode.value })
  cardInput.value = ''
  visible.value = true
}

function openEdit(rec) {
  Object.assign(form, { ...rec, enabled: !!rec.enabled })
  cardInput.value = ''
  visible.value = true
}

async function save() {
  if (!form.name.trim()) return Message.warning('名称不能为空')
  saving.value = true
  try {
    const body = JSON.stringify({
      mode: form.mode,
      name: form.name.trim(),
      kind: form.kind,
      value: Number(form.value) || 0,
      weight: Number(form.weight) || 1,
      enabled: !!form.enabled,
      is_hidden: form.is_hidden ? 1 : 0,
      sort_order: Number(form.sort_order) || 0,
    })
    let prizeId = form.id
    if (prizeId) {
      await api(`/api/admin/lottery/prizes/${prizeId}`, { method: 'PUT', body })
    } else {
      const r = await api('/api/admin/lottery/prizes', { method: 'POST', body })
      prizeId = r.id
    }
    if (form.kind === 'card' && cardInput.value.trim()) {
      const imp = await api('/api/admin/lottery/cards', {
        method: 'POST',
        body: JSON.stringify({ prize_id: prizeId, text: cardInput.value }),
      })
      Message.success(`卡密导入 ${imp.added} 条，重复 ${imp.duplicated} 条`)
    }
    Message.success('已保存')
    visible.value = false
    mode.value = form.mode
    load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    saving.value = false
  }
}

async function toggle(rec, on) {
  try {
    await api(`/api/admin/lottery/prizes/${rec.id}`, {
      method: 'PUT',
      body: JSON.stringify({ ...rec, enabled: on }),
    })
    rec.enabled = on ? 1 : 0
  } catch (e) {
    Message.error(e.message)
  }
}

function openCards(rec) {
  cardTarget.value = rec
  cardText.value = ''
  cardVisible.value = true
}

async function importCards() {
  if (!cardText.value.trim()) return Message.warning('先把卡密粘进来')
  cardSaving.value = true
  try {
    const r = await api('/api/admin/lottery/cards', {
      method: 'POST',
      body: JSON.stringify({ prize_id: cardTarget.value.id, text: cardText.value }),
    })
    Message.success(`导入 ${r.added} 条，重复 ${r.duplicated} 条，现有 ${r.unused} 条未用`)
    cardVisible.value = false
    load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    cardSaving.value = false
  }
}

async function del(rec) {
  try {
    await api(`/api/admin/lottery/prizes/${rec.id}`, { method: 'DELETE' })
    Message.success('已删除')
    load()
  } catch (e) {
    Message.error(e.message)
  }
}

async function searchUser() {
  searching.value = true
  try {
    const r = await api(`/api/admin/users?limit=20&q=${encodeURIComponent(q.value.trim())}`)
    found.value = r.items || []
    if (found.value.length === 1) targetId.value = found.value[0].id
    if (!found.value.length) Message.warning('没搜到用户')
  } catch (e) {
    Message.error(e.message)
  } finally {
    searching.value = false
  }
}

async function grant() {
  if (!targetId.value) return Message.warning('先选一个用户')
  if (!grantPoints.value && !grantTickets.value) return Message.warning('填个数量')
  granting.value = true
  try {
    const r = await api('/api/admin/lottery/grant', {
      method: 'POST',
      body: JSON.stringify({
        user_id: targetId.value,
        points: Number(grantPoints.value) || 0,
        tickets: Number(grantTickets.value) || 0,
      }),
    })
    Message.success(`已发放：积分 ${r.points} / 券 ${r.tickets}`)
    grantPoints.value = null
    grantTickets.value = null
    searchUser()
  } catch (e) {
    Message.error(e.message)
  } finally {
    granting.value = false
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
  gap: 12px;
  flex-wrap: wrap;
}
.mode-card {
  padding-bottom: 6px;
}
.workbench {
  display: grid;
  grid-template-columns: 360px minmax(0, 1fr);
  gap: 14px;
  align-items: start;
}
.section-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px;
  margin-bottom: 12px;
}
.card-title {
  font-weight: 700;
  font-size: 15px;
}
/* 全局 style.css 把 td 背景设成全透明，固定列横向滚动时下层内容会透出来 */
:deep(.arco-table-col-fixed-right) {
  background: #111827 !important;
}
.wheel-card {
  min-width: 0;
}
.wheel-wrap {
  display: grid;
  place-items: center;
  min-height: 300px;
}
.wheel {
  width: min(320px, 100%);
  height: auto;
  overflow: visible;
}
.seg {
  cursor: pointer;
  transition: opacity 0.15s ease;
}
.seg:hover {
  opacity: 0.82;
}
.wheel-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
  margin-top: 10px;
  color: var(--xy-sub);
  font-size: 12px;
}
.wheel-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.wheel-legend i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.pool-preview {
  min-height: 300px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  text-align: center;
}
.pool-orb {
  width: 96px;
  height: 96px;
  border-radius: 26px;
  display: grid;
  place-items: center;
  font-size: 38px;
  font-weight: 800;
  color: #fff;
  background: linear-gradient(135deg, #8b6cff, #3fd0ff);
  box-shadow: 0 18px 40px -18px rgba(63, 208, 255, 0.6);
}
.pool-title {
  font-size: 18px;
  font-weight: 700;
}
.two {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}
@media (max-width: 1060px) {
  .workbench {
    grid-template-columns: minmax(0, 1fr);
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
  .mode-card :deep(.arco-tabs-nav .arco-tabs-tab) {
    margin: 0 2px;
    padding: 5px 10px;
    font-size: 12px;
  }
  .section-head {
    flex-direction: column;
    align-items: stretch;
  }
  .wheel-wrap {
    min-height: 240px;
  }
  .pool-preview {
    min-height: 220px;
  }
  .two {
    grid-template-columns: 1fr;
  }
  .arco-radio-group {
    flex-wrap: wrap;
  }
}
</style>
