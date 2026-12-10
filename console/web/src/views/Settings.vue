<template>
  <div class="page">
    <div class="head">
      <div>
        <h2 class="xy-title">账号安全</h2>
        <p class="xy-sub">控制台登录账号，存在服务器本地库；改完密码要重新登录一次</p>
      </div>
    </div>

    <div class="xy-card" style="max-width: 560px">
      <a-spin :loading="loading" style="width: 100%">
        <a-form :model="form" layout="vertical">
          <a-form-item label="当前用户名">
            <a-input v-model="form.newUsername" placeholder="用户名" allow-clear />
          </a-form-item>
          <a-form-item label="当前密码（必须填）">
            <a-input-password v-model="form.currentPassword" placeholder="验证身份用" />
          </a-form-item>
          <div class="two">
            <a-form-item label="新密码（留空不修改）">
              <a-input-password v-model="form.newPassword" placeholder="至少 6 位" />
            </a-form-item>
            <a-form-item label="确认新密码">
              <a-input-password v-model="form.confirm" placeholder="再输一次" />
            </a-form-item>
          </div>
        </a-form>
        <div class="foot">
          <a-button type="primary" :loading="saving" @click="save">保存</a-button>
          <span class="xy-sub">只改用户名不会掉登录；改密码后所有旧 cookie 立即失效</span>
        </div>
      </a-spin>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Message } from '@arco-design/web-vue'
import { api, auth } from '../api'

const router = useRouter()
const loading = ref(false)
const saving = ref(false)
const form = reactive({ newUsername: '', currentPassword: '', newPassword: '', confirm: '' })

async function load() {
  loading.value = true
  try {
    const r = await api('/api/admin/account')
    form.newUsername = r.user || ''
  } catch (e) {
    Message.error(e.message)
  } finally {
    loading.value = false
  }
}

async function save() {
  if (!form.currentPassword) return Message.warning('先填当前密码')
  if (form.newPassword && form.newPassword !== form.confirm) return Message.warning('两次新密码不一致')
  saving.value = true
  try {
    const r = await api('/api/admin/account', {
      method: 'PUT',
      body: JSON.stringify({
        current_password: form.currentPassword,
        new_username: form.newUsername.trim(),
        new_password: form.newPassword,
      }),
    })
    form.currentPassword = ''
    form.newPassword = ''
    form.confirm = ''
    form.newUsername = r.user || form.newUsername
    if (r.relogin) {
      auth.logged = false
      Message.success('密码已修改，请用新密码重新登录')
      router.replace({ path: '/login', query: { next: '/settings' } })
    } else {
      Message.success('用户名已更新')
    }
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
  gap: 12px;
  flex-wrap: wrap;
}
.foot {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}
.two {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}
@media (max-width: 768px) {
  .two {
    grid-template-columns: 1fr;
  }
}
</style>
