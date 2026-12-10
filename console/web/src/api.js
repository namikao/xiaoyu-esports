import { reactive } from 'vue'

export const auth = reactive({ logged: false, checked: false })

export async function api(path, opts = {}) {
  const headers = { ...(opts.headers || {}) }
  if (opts.body && !(opts.body instanceof FormData)) {
    headers['Content-Type'] = 'application/json'
  }
  const r = await fetch(path, { credentials: 'same-origin', ...opts, headers })
  if (r.status === 401) {
    auth.logged = false
    throw new Error('未登录')
  }
  const text = await r.text()
  let j = null
  try {
    j = text ? JSON.parse(text) : null
  } catch {
    j = { raw: text }
  }
  if (!r.ok) throw new Error((j && (j.detail || j.message)) || 'HTTP ' + r.status)
  return j
}

export function uploadFile(path, file) {
  const fd = new FormData()
  fd.append('file', file)
  return api(path, { method: 'POST', body: fd })
}

// 带进度的上传（fetch 拿不到上传进度，只能用 XHR）。onProgress 收到 0~1。
export function uploadWithProgress(path, fd, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest()
    xhr.open('POST', path)
    xhr.withCredentials = true
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable) onProgress(e.loaded / e.total)
    }
    xhr.onload = () => {
      let j = null
      try {
        j = xhr.responseText ? JSON.parse(xhr.responseText) : null
      } catch {
        j = { raw: xhr.responseText }
      }
      if (xhr.status === 401) auth.logged = false
      if (xhr.status >= 200 && xhr.status < 300) resolve(j)
      else reject(new Error((j && (j.detail || j.message)) || 'HTTP ' + xhr.status))
    }
    xhr.onerror = () => reject(new Error('网络错误'))
    xhr.send(fd)
  })
}

export async function checkLogin() {
  try {
    await api('/api/admin/me')
    auth.logged = true
  } catch {
    auth.logged = false
  }
  auth.checked = true
  return auth.logged
}

export function fmtSize(n) {
  if (!n) return '-'
  if (n < 1024) return n + ' B'
  if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB'
  return (n / 1024 / 1024).toFixed(2) + ' MB'
}
