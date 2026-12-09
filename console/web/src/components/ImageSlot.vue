<template>
  <div>
    <div class="xy-slot" :class="{ cover }">
      <img v-if="modelValue" :src="modelValue" alt="" />
      <div v-else class="xy-empty">
        <div>{{ hint }}</div>
        <div style="margin-top: 4px">点击下方「上传」</div>
      </div>
    </div>
    <div class="row">
      <a-button size="small" type="primary" :loading="busy" @click="pick">上传</a-button>
      <a-button size="small" :disabled="!modelValue" @click="clear">清除</a-button>
      <a-button size="small" :disabled="!modelValue" @click="copy">复制链接</a-button>
    </div>
    <input ref="fileEl" type="file" accept="image/png,image/jpeg,image/webp" hidden @change="onFile" />
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { uploadFile } from '../api'
import { copyText } from '../utils'

const props = defineProps({
  modelValue: { type: String, default: '' },
  hint: { type: String, default: '还没有图片' },
  cover: { type: Boolean, default: false },
})
const emit = defineEmits(['update:modelValue'])
const fileEl = ref(null)
const busy = ref(false)

function pick() {
  fileEl.value?.click()
}

async function onFile(e) {
  const file = e.target.files?.[0]
  e.target.value = ''
  if (!file) return
  if (file.size > 8 * 1024 * 1024) {
    Message.warning('图片不要超过 8MB')
    return
  }
  busy.value = true
  try {
    const r = await uploadFile('/api/admin/media', file)
    emit('update:modelValue', r.item.url)
    Message.success('已上传')
  } catch (err) {
    Message.error(err.message)
  } finally {
    busy.value = false
  }
}

function clear() {
  emit('update:modelValue', '')
}

async function copy() {
  if (await copyText(props.modelValue)) Message.success('链接已复制')
  else Message.warning('复制失败，手动选中地址吧')
}
</script>

<style scoped>
.row {
  display: flex;
  gap: 8px;
  margin-top: 10px;
  flex-wrap: wrap;
}
@media (max-width: 768px) {
  .xy-slot {
    min-height: 120px;
  }
  .xy-slot img {
    height: 140px;
  }
  .row .arco-btn {
    flex: 1 1 0;
  }
}
</style>
