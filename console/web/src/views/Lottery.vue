<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">抽奖配置</h2>
        <p class="xy-sub">
          免费盘扣积分，收费盘 / 刮刮乐 / 盲盒可选用券或用积分；扇区大小按权重计算，点扇区或列表行直接编辑奖品。
          卡密类奖品只选卡密池，卡密内容统一在「卡密管理」导入。
        </p>
      </div>
      <a-space wrap>
        <a-button @click="$router.push('/lottery-logs')">抽奖记录</a-button>
        <a-button @click="load">刷新</a-button>
        <a-button type="primary" @click="openCreate">新增奖品</a-button>
      </a-space>
    </div>

    <div class="xy-card pay-card">
      <div class="section-head" style="margin-bottom: 8px">
        <div>
          <div class="card-title">支付换算</div>
          <div class="xy-sub">收费盘 / 刮刮乐 / 盲盒用户可选用券或用积分，这里定 1 张券抵多少积分，保存即生效。</div>
        </div>
      </div>
      <a-space wrap>
        <span>1 张抽奖券 =</span>
        <a-input-number v-model="pointsPerTicket" :min="1" :max="1000000" style="width: 160px" />
        <span>积分</span>
        <a-button type="primary" :loading="savingRate" @click="saveRate">保存</a-button>
      </a-space>
    </div>


    <div class="xy-card">
      <div class="section-head" style="margin-bottom: 8px">
        <div>
          <div class="card-title">十连抽</div>
          <div class="xy-sub">
            开启后 App 收费盘多一个「十连抽」按钮，一次抽 10 次、只扣一次费（下面的券数）。
            没开就不显示，老版本 App 也不受影响。
          </div>
        </div>
      </div>
      <a-space wrap>
        <a-switch v-model="tenEnabled" />
        <span>开放十连抽</span>
        <span style="margin-left: 12px">十次共扣</span>
        <a-input-number v-model="tenCost" :min="1" :max="1000" style="width: 140px" />
        <span>张券（积分按 1 券 = 上面那个积分数折算）</span>
        <a-button type="primary" :loading="savingTen" @click="saveTen">保存</a-button>
      </a-space>
    </div>
    <div class="xy-card mode-card">
      <a-tabs v-model:active-key="mode" type="rounded" @change="load">
        <a-tab-pane key="free" title="免费盘 · 积分" />
        <a-tab-pane key="paid" title="收费盘 · 券/积分" />
        <a-tab-pane key="scratch" title="刮刮乐 · 券/积分" />
        <a-tab-pane key="box" title="潮玩盲盒 · 券/积分" />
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
            <a-table-column title="卡密池" :width="200">
              <template #cell="{ record }">
                <template v-if="record.kind === 'card'">
                  <div v-if="record.pool_name">
                    {{ record.pool_name }}<span v-if="record.pool_project" class="xy-sub"> · {{ record.pool_project }}</span>
                  </div>
                  <div v-else class="warn">未绑定卡密池，抽中会从通用池取</div>
                </template>
                <span v-else class="xy-sub">—</span>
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
                <a-button size="mini" @click="openEdit(record)">编辑</a-button>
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
        <a-form-item v-if="form.kind === 'card'" label="卡密池（卡密统一在「卡密管理」导入，这里只选池）">
          <a-select
            v-if="pools.length"
            :model-value="poolIndex >= 0 ? poolIndex : undefined"
            placeholder="选一个卡密池"
            allow-clear
            @change="(i) => pickPool(i)"
          >
            <a-option v-for="(p, i) in pools" :key="i" :value="i">
              {{ p.name }}<template v-if="p.project"> · {{ p.project }}</template>（剩 {{ p.unused }} 张）
            </a-option>
          </a-select>
          <div v-else class="xy-sub">
            还没有卡密池，先去
            <a href="#" @click.prevent="$router.push('/cards')">「卡密管理」导入卡密</a>
            ：填的「名称 + 项目」就是一个池。
          </div>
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

const pools = ref([])

// 1 张券抵多少积分（app_config.lottery_points_per_ticket）
const pointsPerTicket = ref(1000)
const savingRate = ref(false)
const tenEnabled = ref(false)
const tenCost = ref(10)
const savingTen = ref(false)

async function saveTen() {
  const n = Math.floor(Number(tenCost.value) || 0)
  if (n < 1) return Message.warning('十连抽至少扣 1 张券')
  savingTen.value = true
  try {
    await api('/api/admin/config', {
      method: 'PUT',
      body: JSON.stringify({
        items: { lottery_ten_enabled: tenEnabled.value ? '1' : '0', lottery_ten_cost: String(n) },
      }),
    })
    tenCost.value = n
    Message.success('已保存')
  } catch (e) {
    Message.error(e.message)
  } finally {
    savingTen.value = false
  }
}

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

const empty = {
  id: 0, mode: 'free', name: '', kind: 'points', value: 10, weight: 10, enabled: true,
  sort_order: 0, is_hidden: 0, pool_name: '', pool_project: '',
}
const form = reactive({ ...empty })
// 下拉用下标当值：池名/项目里可能有任何字符，下标不会歧义。
const poolIndex = computed(() =>
  pools.value.findIndex((p) => p.name === form.pool_name && p.project === form.pool_project),
)

function pickPool(i) {
  const p = pools.value[i]
  form.pool_name = p ? p.name : ''
  form.pool_project = p ? p.project : ''
}

function kindText(k) {
  return { none: '谢谢参与', points: '积分', tickets: '抽奖券', physical: '实物', card: '卡密' }[k] || k
}
function kindColor(k) {
  return { none: 'gray', points: 'arcoblue', tickets: 'green', physical: 'orange', card: 'gold' }[k] || 'gray'
}

async function loadPools() {
  try {
    const r = await api('/api/admin/lottery/pools')
    pools.value = r.items || []
  } catch (e) {
    Message.error(e.message)
  }
}

async function loadRate() {
  try {
    const kv = await api('/api/admin/config')
    const n = Number(kv.lottery_points_per_ticket)
    pointsPerTicket.value = Number.isFinite(n) && n > 0 ? n : 1000
    tenEnabled.value = ['1', 'true', 'on', 'yes'].includes(String(kv.lottery_ten_enabled ?? '0').toLowerCase())
    const c = Number(kv.lottery_ten_cost)
    tenCost.value = Number.isFinite(c) && c > 0 ? c : 10
  } catch (e) {
    Message.error(e.message)
  }
}

async function saveRate() {
  const n = Math.floor(Number(pointsPerTicket.value) || 0)
  if (n < 1) return Message.warning('至少 1 积分')
  savingRate.value = true
  try {
    await api('/api/admin/config', {
      method: 'PUT',
      body: JSON.stringify({ items: { lottery_points_per_ticket: String(n) } }),
    })
    pointsPerTicket.value = n
    Message.success('已保存')
  } catch (e) {
    Message.error(e.message)
  } finally {
    savingRate.value = false
  }
}

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/lottery/prizes')
    prizes.value = (r.items || []).filter((p) => p.mode === mode.value)
    loadPools()
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, empty, { mode: mode.value })
  visible.value = true
}

function openEdit(rec) {
  Object.assign(form, { ...rec, enabled: !!rec.enabled })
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
      pool_name: form.kind === 'card' ? form.pool_name || '' : '',
      pool_project: form.kind === 'card' ? form.pool_project || '' : '',
    })
    if (form.id) {
      await api(`/api/admin/lottery/prizes/${form.id}`, { method: 'PUT', body })
    } else {
      await api('/api/admin/lottery/prizes', { method: 'POST', body })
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
  loadRate()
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
.warn {
  color: #ffb25e;
  font-size: 12px;
  line-height: 1.4;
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
