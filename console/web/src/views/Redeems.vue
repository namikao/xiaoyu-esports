<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">兑换码</h2>
        <p class="xy-sub">
          生成积分 / 抽奖券卡密，客户端在客服菜单「兑换码」里输入，兑换后直接到账。卡密一次性使用。
        </p>
      </div>
    </div>

    <div class="xy-card">
      <div class="card-title">生成兑换码</div>
      <div class="three">
        <a-select v-model="kind" style="width: 100%">
          <a-option value="tickets">抽奖券</a-option>
          <a-option value="points">积分</a-option>
        </a-select>
        <div>
          <div class="fl">{{ kind === 'points' ? '积分数量' : '每张券数量' }}</div>
          <a-input-number
            v-model="value"
            :min="1"
            :max="1000000"
            :placeholder="kind === 'points' ? '填多少积分' : '填多少张券'"
            style="width: 100%"
          />
        </div>
        <div>
          <div class="fl">生成张数</div>
          <a-input-number v-model="count" :min="1" :max="200" placeholder="默认 1 张" style="width: 100%" />
        </div>
      </div>
      <p class="xy-sub" style="margin-top: 8px">
        积分码一张对应固定积分：生成时填多少，客户端兑换就到账多少；默认生成 1 张，需要批量再改张数。
      </p>
      <a-space wrap style="margin-top: 10px">
        <a-input v-model="batch" placeholder="批次备注，可空" allow-clear style="width: 200px" />
        <a-button type="primary" :loading="saving" @click="generate">生成</a-button>
        <a-button v-if="codes.length" @click="copyCodes">复制全部</a-button>
        <a-button v-if="codes.length" @click="codes = []">清空</a-button>
      </a-space>
      <a-textarea
        v-if="codes.length"
        :model-value="codes.join('\n')"
        readonly
        :auto-size="{ minRows: 6, maxRows: 16 }"
        style="margin-top: 10px"
      />
      <p v-if="codes.length" class="xy-sub" style="margin-top: 8px">
        本次生成 {{ codes.length }} 张，复制后发给用户或导出保存。
      </p>
    </div>

    <div class="xy-card">
      <div class="card-title">兑换记录</div>
      <a-space wrap style="margin-bottom: 10px">
        <a-select v-model="used" style="width: 120px" @change="load">
          <a-option value="0">未使用</a-option>
          <a-option value="1">已使用</a-option>
          <a-option value="all">全部</a-option>
        </a-select>
        <a-button :loading="loading" @click="load">刷新</a-button>
      </a-space>
      <a-table :data="items" :loading="loading" :pagination="false" size="small" row-key="id" :scroll="{ x: 'max-content' }">
        <template #columns>
          <a-table-column title="卡密" data-index="code" />
          <a-table-column title="类型" :width="90">
            <template #cell="{ record }">{{ record.kind === 'tickets' ? '抽奖券' : '积分' }}</template>
          </a-table-column>
          <a-table-column title="数量" data-index="value" :width="80" />
          <a-table-column title="状态" :width="90">
            <template #cell="{ record }">
              <a-tag v-if="record.used_by" size="small" color="gray">已使用</a-tag>
              <a-tag v-else size="small" color="green">未使用</a-tag>
            </template>
          </a-table-column>
          <a-table-column title="使用者" :width="140">
            <template #cell="{ record }">{{ record.used_nick || '—' }}</template>
          </a-table-column>
          <a-table-column title="使用时间" data-index="used_at" :width="160" />
          <a-table-column title="生成时间" data-index="created_at" :width="160" />
        </template>
      </a-table>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const kind = ref('tickets')
const value = ref(1)
const count = ref(1)
const batch = ref('')
const codes = ref([])
const saving = ref(false)

const used = ref('0')
const items = ref([])
const loading = ref(false)

async function generate() {
  if (!value.value || value.value < 1) return Message.warning('填每张的数量')
  saving.value = true
  try {
    const r = await api('/api/admin/lottery/redeems', {
      method: 'POST',
      body: JSON.stringify({
        kind: kind.value,
        value: Number(value.value) || 1,
        count: Number(count.value) || 1,
        batch: batch.value.trim(),
      }),
    })
    codes.value = (r.items || []).map((x) => x.code)
    Message.success(`已生成 ${codes.value.length} 张`)
    load()
  } catch (e) {
    Message.error(e.message)
  } finally {
    saving.value = false
  }
}

async function copyCodes() {
  try {
    await navigator.clipboard.writeText(codes.value.join('\n'))
    Message.success('卡密已复制')
  } catch (e) {
    Message.warning('复制失败，手动选中文本框复制吧')
  }
}

async function load() {
  loading.value = true
  try {
    const r = await api(`/api/admin/lottery/redeems?used=${used.value}&limit=200`)
    items.value = r.items || []
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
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
}
.three {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  align-items: end;
}
.fl {
  color: var(--xy-sub);
  font-size: 12px;
  margin-bottom: 4px;
}
@media (max-width: 768px) {
  .three {
    grid-template-columns: 1fr;
  }
}
</style>
