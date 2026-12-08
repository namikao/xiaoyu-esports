<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">抽奖记录</h2>
        <p class="xy-sub">所有用户的中奖、消耗和兑换码记录，按时间倒序，可翻页查看。</p>
      </div>
      <a-space wrap>
        <a-button @click="$router.push('/lottery')">返回抽奖配置</a-button>
        <a-button :loading="loading" @click="load">刷新</a-button>
      </a-space>
    </div>

    <div class="xy-card">
      <a-table :data="items" :loading="loading" :pagination="false" size="small" :scroll="{ x: 760 }">
        <template #columns>
          <a-table-column title="用户" :width="170">
            <template #cell="{ record }">{{ record.nick || record.email || '—' }}</template>
          </a-table-column>
          <a-table-column title="盘" :width="90">
            <template #cell="{ record }">
              <a-tag size="small" :color="modeColor(record.mode)">{{ modeText(record.mode) }}</a-tag>
            </template>
          </a-table-column>
          <a-table-column title="中奖 / 兑换" data-index="prize_name" />
          <a-table-column title="消耗" data-index="cost" :width="80" />
          <a-table-column title="时间" data-index="created_at" :width="170" />
        </template>
      </a-table>
      <div class="pager">
        <a-pagination
          :total="total"
          :current="page"
          :page-size="pageSize"
          :page-size-options="[20, 50, 100]"
          show-total
          show-jumper
          show-page-size
          @change="onPage"
          @page-size-change="onSize"
        />
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)

const modeText = (m) =>
  ({ free: '免费盘', paid: '收费盘', scratch: '刮刮乐', box: '盲盒', redeem: '兑换码' }[m] || m)
const modeColor = (m) =>
  ({ free: 'arcoblue', paid: 'green', scratch: 'orange', box: 'purple', redeem: 'gold' }[m] || 'gray')

async function load() {
  loading.value = true
  try {
    const offset = (page.value - 1) * pageSize.value
    const r = await api(`/api/admin/lottery/logs?limit=${pageSize.value}&offset=${offset}`)
    items.value = r.items || []
    total.value = r.total || 0
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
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
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
</style>
