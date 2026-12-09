<template>
  <div class="chat">
    <div class="xy-card threads">
      <div class="card-title">会话</div>
      <a-spin :loading="loading" style="width: 100%">
        <div
          v-for="t in threads"
          :key="t.id"
          class="thread"
          :class="{ on: current && current.id === t.id }"
          @click="open(t)"
        >
          <div class="thread-head">
            <b>{{ t.user_nick || '匿名用户' }}</b>
            <a-tag v-if="t.unread" size="small" color="orange">{{ t.unread }} 未读</a-tag>
          </div>
          <div class="thread-last">{{ t.last_message || '（暂无消息）' }}</div>
          <div class="thread-time">{{ t.updated_at }}</div>
        </div>
        <a-empty v-if="!threads.length" description="还没有会话" />
      </a-spin>
    </div>

    <div class="xy-card panel">
      <template v-if="current">
        <div class="card-title">{{ current.user_nick }} → {{ current.agent_nick }}</div>
        <div class="msgs" ref="msgsEl">
          <div v-for="m in messages" :key="m.id" class="msg" :class="m.sender === 'agent' ? 'admin' : 'user'">
            <div class="bubble" :class="[m.kind === 'image' ? 'media' : '', m.kind === 'revoked' ? 'revoked' : '']">
              <span v-if="m.kind === 'revoked'">该消息已撤回</span>
              <a v-else-if="m.kind === 'image'" :href="m.media_url" target="_blank" rel="noreferrer">
                <img :src="m.media_url" class="thumb" alt="图片消息" loading="lazy" />
              </a>
              <template v-else>{{ m.body }}</template>
            </div>
            <div class="msg-time">{{ m.created_at }}</div>
          </div>
          <a-empty v-if="!messages.length" description="暂无消息" />
        </div>
        <div class="reply">
          <a-textarea v-model="text" placeholder="回复用户…" :auto-size="{ minRows: 2, maxRows: 5 }" />
          <a-button type="primary" :loading="sending" @click="send">发送</a-button>
        </div>
      </template>
      <a-empty v-else description="左边选一个会话" />
    </div>
  </div>
</template>

<script setup>
import { nextTick, onMounted, onUnmounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const threads = ref([])
const messages = ref([])
const current = ref(null)
const text = ref('')
const loading = ref(false)
const sending = ref(false)
const msgsEl = ref(null)
let timer = null
let lastCount = -1

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    const r = await api('/api/admin/service/threads?limit=100')
    threads.value = r.items || []
  } catch (e) {
    if (!silent) Message.error(e.message)
  } finally {
    loading.value = false
  }
}

async function loadMessages(t, silent = false) {
  try {
    const r = await api(`/api/admin/service/messages?thread_id=${t.id}`)
    const items = r.items || []
    const grew = items.length !== lastCount
    messages.value = items
    lastCount = items.length
    t.unread = 0
    if (!silent || grew) {
      await nextTick()
      if (msgsEl.value) msgsEl.value.scrollTop = msgsEl.value.scrollHeight
    }
  } catch (e) {
    if (!silent) Message.error(e.message)
  }
}

async function open(t) {
  current.value = t
  lastCount = -1
  await loadMessages(t)
  load(true)
}

async function send() {
  const body = text.value.trim()
  if (!body || !current.value) return
  sending.value = true
  try {
    await api('/api/admin/service/reply', {
      method: 'POST',
      body: JSON.stringify({ thread_id: current.value.id, body }),
    })
    text.value = ''
    lastCount = -1
    await loadMessages(current.value)
    load(true)
  } catch (e) {
    Message.error(e.message)
  } finally {
    sending.value = false
  }
}

onMounted(() => {
  load()
  // 4 秒拉一次，App 端新消息/新会话不用手动刷新
  timer = setInterval(() => {
    load(true)
    if (current.value) loadMessages(current.value, true)
  }, 4000)
})

onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.chat {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 14px;
}
.threads {
  max-height: calc(100vh - 180px);
  overflow: auto;
}
.thread {
  padding: 10px;
  border-radius: 10px;
  cursor: pointer;
  border: 1px solid transparent;
}
.thread:hover {
  background: rgba(255, 255, 255, 0.04);
}
.thread.on {
  border-color: rgba(47, 216, 255, 0.4);
  background: rgba(47, 216, 255, 0.08);
}
.thread-head {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  align-items: center;
}
.thread-last {
  color: var(--xy-sub);
  font-size: 12px;
  margin-top: 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.thread-time {
  color: var(--xy-sub);
  font-size: 11px;
  margin-top: 2px;
}
.panel {
  display: flex;
  flex-direction: column;
  min-height: 460px;
}
.msgs {
  flex: 1;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 10px 0;
}
.msg {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 3px;
}
.msg.admin {
  align-items: flex-end;
}
.bubble {
  max-width: 76%;
  padding: 9px 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.06);
  font-size: 13px;
  line-height: 1.6;
  white-space: pre-wrap;
}
.msg.admin .bubble {
  background: linear-gradient(135deg, rgba(46, 107, 255, 0.55), rgba(47, 216, 255, 0.35));
}
.bubble.media {
  padding: 0;
  background: transparent;
}
.bubble .thumb {
  max-width: 240px;
  max-height: 240px;
  border-radius: 10px;
  display: block;
}
.bubble.revoked {
  color: var(--xy-sub);
  font-style: italic;
  font-size: 12px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px dashed rgba(120, 170, 255, 0.2);
}
.msg-time {
  font-size: 10.5px;
  color: var(--xy-sub);
}
.reply {
  display: flex;
  gap: 10px;
  align-items: flex-end;
  margin-top: 10px;
}
.card-title {
  font-weight: 700;
  margin-bottom: 10px;
}
@media (max-width: 768px) {
  .chat {
    grid-template-columns: 1fr;
  }
  .threads {
    max-height: 220px;
  }
  .panel {
    min-height: 60vh;
  }
  .reply {
    flex-direction: column;
    align-items: stretch;
  }
  .reply .arco-btn {
    width: 100%;
  }
  .bubble {
    max-width: 86%;
    word-break: break-word;
  }
  .card-title {
    word-break: break-word;
  }
}
</style>
