<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">发信邮箱</h2>
        <p class="xy-sub">QQ 邮箱 → 设置 → 账户 → 开启 SMTP → 生成授权码，把授权码填这里</p>
      </div>
    </div>

    <div class="xy-card" style="max-width: 620px">
      <a-spin :loading="loading" style="width: 100%">
        <a-form :model="form" layout="vertical">
          <a-form-item label="发件邮箱">
            <a-input v-model="form.user" placeholder="example@qq.com" />
          </a-form-item>
          <a-form-item label="授权码（不是 QQ 密码，留空表示不修改）">
            <a-input-password v-model="form.pass" placeholder="留空表示不修改" />
          </a-form-item>
          <div class="two">
            <a-form-item label="SMTP 服务器">
              <a-input v-model="form.host" placeholder="smtp.qq.com" />
            </a-form-item>
            <a-form-item label="端口">
              <a-input-number v-model="form.port" :min="1" :max="65535" style="width: 100%" />
            </a-form-item>
          </div>
        </a-form>
        <div class="foot">
          <a-button type="primary" :loading="saving" @click="save">保存</a-button>
          <span class="xy-sub">{{ configured ? '已配置：验证码会真的发到 QQ 邮箱' : '未配置：验证码只显示在 App 里' }}</span>
        </div>
        <a-divider />
        <div class="test">
          <a-input v-model="testTo" placeholder="测试收件邮箱" />
          <a-button :loading="testing" @click="test">发送测试</a-button>
        </div>
      </a-spin>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'

const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const configured = ref(false)
const testTo = ref('')
const form = reactive({ user: '', pass: '', host: 'smtp.qq.com', port: 465 })

async function load() {
  loading.value = true
  try {
    const m = await api('/api/admin/smtp')
    form.user = m.user || ''
    form.host = m.host || 'smtp.qq.com'
    form.port = m.port || 465
    form.pass = ''
    configured.value = !!m.configured
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

async function save() {
  saving.value = true
  try {
    const r = await api('/api/admin/smtp', {
      method: 'POST',
      body: JSON.stringify({ ...form, port: Number(form.port) || 465 }),
    })
    configured.value = !!r.configured
    form.pass = ''
    Message.success('已保存，立即生效')
  } catch (e) {
    Message.error(e.message)
  } finally {
    saving.value = false
  }
}

async function test() {
  if (!testTo.value.trim()) return Message.warning('填一个收件邮箱')
  testing.value = true
  try {
    const r = await api('/api/admin/smtp/test', {
      method: 'POST',
      body: JSON.stringify({ to: testTo.value.trim() }),
    })
    Message[r.ok ? 'success' : 'error'](r.ok ? '已发送，去邮箱看看' : r.detail || '发送失败')
  } catch (e) {
    Message.error(e.message)
  } finally {
    testing.value = false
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
.foot {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}
.two {
  display: grid;
  grid-template-columns: 1fr 140px;
  gap: 14px;
}
.test {
  display: flex;
  gap: 10px;
}
@media (max-width: 768px) {
  .two {
    grid-template-columns: 1fr;
  }
  .test {
    flex-direction: column;
    align-items: stretch;
  }
  .test .arco-btn {
    width: 100%;
  }
}
</style>
