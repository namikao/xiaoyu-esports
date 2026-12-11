<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">App 配置</h2>
        <p class="xy-sub">8080 主服务的 app_config 键值对，App 通过 /api/v1/config 读取</p>
      </div>
      <a-space wrap>
        <a-button @click="addRow">添加一项</a-button>
        <a-button :loading="loading" @click="load">刷新</a-button>
        <a-button type="primary" :loading="saving" @click="save">保存</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <div class="field">
        <div class="field-label">
          破晓参数 · 教学内容（JSON）
          <span v-if="meta.version" class="meta">
            版本 {{ meta.version }} · 更新于 {{ meta.updated_at || '—' }}
          </span>
        </div>
        <a-textarea
          v-model="tutorialJson"
          :auto-size="{ minRows: 6, maxRows: 18 }"
          placeholder='{"images":[{"name":"点吐 · 合球延迟","url":"https://…/diantu-delay.jpg"}],"videos":[{"name":"破晓教程","url":"https://…/poxiao-tutorial.mp4"}]}'
        />
        <p class="hint">
          App「参数 · 教学」原生页面按这里渲染：images 是九宫格参数图，videos 是内嵌视频。
          留空或 JSON 写错就用内置默认（9 张参数图 + 2 个视频），不会白屏。
        </p>
        <a-space>
          <a-button size="small" @click="tutorialJson = ''">恢复默认</a-button>
        </a-space>
      </div>
    </div>

    <div class="xy-card">
      <div class="field-pair">
        <div class="field">
          <div class="field-label">网盘链接</div>
          <a-input
            v-model="tutorial"
            placeholder="https://… 留空则 App 不显示「网盘」按钮"
            allow-clear
          />
          <p class="hint">
            App 顶部「网盘」按钮用系统浏览器打开（小飞机网盘：参数图 + 教程视频原文件）。
          </p>
        </div>
        <div class="field">
          <div class="field-label">网页版教学页（可选）</div>
          <a-input
            v-model="mirror"
            placeholder="http://… 控制台托管的 tutorial.html"
            allow-clear
          />
          <p class="hint">
            App 已改为原生页面，这个只留给浏览器直接访问（控制台 /tutorial.html）。
          </p>
        </div>
      </div>
    </div>

    <div class="xy-card">
      <div class="field">
        <div class="field-label">客服自动回复</div>
        <p class="hint">
          客服离线时立刻回一条；或用户消息放了 N 分钟还没人回时自动回。
          文案、开关、延迟都能改，客服真实回复后重新计时。
        </p>
      </div>
      <div class="field-pair">
        <div class="field">
          <div class="field-label">总开关</div>
          <a-switch v-model="autoReply.enabled" />
          <p class="hint">关闭后完全不自动回复。</p>
        </div>
        <div class="field">
          <div class="field-label">客服离线时立即回</div>
          <a-switch v-model="autoReply.whenOffline" />
          <p class="hint">客服不在线时，用户一发消息就回。</p>
        </div>
        <div class="field">
          <div class="field-label">多久没回自动回复（分钟）</div>
          <a-input-number v-model="autoReply.delayMin" :min="0" :max="1440" :precision="0" style="width: 100%" />
          <p class="hint">0 = 下一轮扫描（约 5 秒）就回；默认 5 分钟。</p>
        </div>
      </div>
      <div class="field">
        <div class="field-label">自动回复文案</div>
        <a-textarea
          v-model="autoReply.text"
          :auto-size="{ minRows: 2, maxRows: 5 }"
          placeholder="如果有急事的话，先进售后群"
        />
        <p class="hint">留空用默认文案「如果有急事的话，先进售后群」；客服没回时，用户每发新消息都会回一条。</p>
      </div>
    </div>

    <div class="xy-card">
      <a-spin :loading="loading" style="width: 100%">
        <div v-for="(row, i) in rows" :key="i" class="row">
          <a-input v-model="row.k" class="k" placeholder="键，如 shop_url" />
          <a-input v-model="row.v" class="v" placeholder="值" />
          <a-button status="danger" size="small" @click="rows.splice(i, 1)">删除</a-button>
        </div>
        <a-empty v-if="!rows.length" description="还没有配置项" />
      </a-spin>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const rows = ref([])
const tutorial = ref('')
const mirror = ref('')
const tutorialJson = ref('')
const meta = ref({ version: '', updated_at: '' })
const loading = ref(false)
const saving = ref(false)
const autoReply = ref({ enabled: true, whenOffline: true, delayMin: 5, text: '' })

const AUTO_REPLY_KEYS = [
  'service_auto_reply_enabled',
  'service_auto_reply_text',
  'service_auto_reply_delay_min',
  'service_auto_reply_when_offline',
]

async function load() {
  loading.value = true
  try {
    const kv = await api('/api/admin/config')
    tutorial.value = (kv && kv.tutorial_url) || ''
    mirror.value = (kv && kv.tutorial_mirror_url) || ''
    tutorialJson.value = (kv && kv.tutorial_json) || ''
    const delay = Number.parseInt((kv && kv.service_auto_reply_delay_min) ?? '', 10)
    autoReply.value = {
      enabled: (kv && kv.service_auto_reply_enabled) !== '0',
      whenOffline: (kv && kv.service_auto_reply_when_offline) !== '0',
      delayMin: Number.isFinite(delay) ? delay : 5,
      text: (kv && kv.service_auto_reply_text) || '',
    }
    meta.value = await api('/api/admin/tutorial').catch(() => ({ version: '', updated_at: '' }))
    rows.value = Object.entries(kv || {})
      .filter(([k]) => k !== 'tutorial_url' && k !== 'tutorial_mirror_url' && k !== 'tutorial_json' && !AUTO_REPLY_KEYS.includes(k))
      .map(([k, v]) => ({ k, v: String(v) }))
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

function addRow() {
  rows.value.push({ k: '', v: '' })
}

async function save() {
  const items = {
    tutorial_url: tutorial.value.trim(),
    tutorial_mirror_url: mirror.value.trim(),
    tutorial_json: tutorialJson.value.trim(),
    service_auto_reply_enabled: autoReply.value.enabled ? '1' : '0',
    service_auto_reply_when_offline: autoReply.value.whenOffline ? '1' : '0',
    service_auto_reply_delay_min: String(autoReply.value.delayMin ?? 5),
    service_auto_reply_text: autoReply.value.text.trim(),
  }
  for (const r of rows.value) {
    if (r.k.trim()) items[r.k.trim()] = r.v
  }
  saving.value = true
  try {
    await api('/api/admin/config', { method: 'PUT', body: JSON.stringify({ items }) })
    Message.success('配置已保存')
    load()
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
  flex-wrap: wrap;
  gap: 10px;
}
.row {
  display: flex;
  gap: 10px;
  margin-bottom: 8px;
  align-items: center;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.field-pair {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
}
.field-pair .field {
  flex: 1 1 260px;
  min-width: 0;
}
.field-label {
  font-weight: 600;
}
.field :deep(.arco-switch) {
  align-self: flex-start;
}
.meta {
  margin-left: 10px;
  font-weight: 400;
  font-size: 12px;
  color: var(--color-text-3);
}
.hint {
  margin: 0;
  color: var(--color-text-3);
  font-size: 12px;
  line-height: 1.5;
}
.row .k {
  flex: 0 0 32%;
  min-width: 0;
}
.row .v {
  flex: 1;
  min-width: 0;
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
  .row {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }
  .row .k,
  .row .v {
    flex: 0 0 auto;
    width: 100%;
  }
  .row > .arco-btn {
    width: 100%;
  }
}
</style>
