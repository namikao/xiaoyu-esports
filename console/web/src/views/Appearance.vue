<template>
  <div class="page">
    <div class="hero xy-card">
      <div class="hero-copy">
        <div class="hero-kicker">APPEARANCE</div>
        <h2>外观与启动图</h2>
        <p>
          开机 Logo、主界面壁纸、聊天背景和玩法底图都在这里。图片走对象存储，
          保存后 App 按版本号拉取，下次启动生效。
        </p>
        <div class="hero-meta">
          <a-tag color="arcoblue">版本 v{{ ver }}</a-tag>
          <span>最后更新：{{ updatedAt || '从没保存过' }}</span>
        </div>
      </div>
      <div class="hero-side">
        <a-radio-group v-model="appName" type="button" size="small" @change="load">
          <a-radio value="xiaoyu">小雨电竞</a-radio>
          <a-radio value="211">211 电竞</a-radio>
        </a-radio-group>
        <a-button type="primary" :loading="saving" @click="save">保存并发布 v{{ ver + 1 }}</a-button>
      </div>
    </div>

    <section class="xy-card section">
      <header class="sec-head">
        <span class="num">01</span>
        <div>
          <h3>开机启动</h3>
          <p>替换启动页中间的 Logo；透明底 PNG 效果最好，也可以放整张启动海报。</p>
        </div>
      </header>
      <div class="boot-grid">
        <div class="boot-preview">
          <ImageSlot v-model="model.boot.logo_url" hint="还没有开机图，App 会用内置的渐变方块" />
        </div>
        <a-form :model="model.boot" layout="vertical" class="boot-form">
          <a-form-item label="显示方式">
            <a-radio-group v-model="model.boot.logo_fit" size="small">
              <a-radio value="contain">完整显示（contain）</a-radio>
              <a-radio value="cover">铺满裁切（cover）</a-radio>
            </a-radio-group>
          </a-form-item>
          <a-form-item :label="`停留时长 ${(model.boot.duration_ms / 1000).toFixed(1)}s`">
            <a-slider v-model="model.boot.duration_ms" :min="800" :max="8000" :step="200" />
          </a-form-item>
          <a-form-item label="保留下方「小雨电竞 × 官方客户端」文案">
            <a-switch v-model="model.boot.show_text" />
          </a-form-item>
        </a-form>
      </div>
    </section>

    <section class="xy-card section">
      <header class="sec-head">
        <span class="num">02</span>
        <div>
          <h3>主界面背景</h3>
          <p>用户自己设置的壁纸优先；没设置时，App 用这里的默认图。</p>
        </div>
      </header>
      <div class="two">
        <div>
          <div class="slot-label">竖屏 · 手机</div>
          <ImageSlot v-model="model.bg.portrait_url" hint="竖屏背景" cover />
        </div>
        <div>
          <div class="slot-label">横屏 · 平板</div>
          <ImageSlot v-model="model.bg.tablet_url" hint="横屏背景" cover />
        </div>
      </div>
      <p class="tip">建议 1080×2340（竖）和 2560×1600（横），JPG 压到 2MB 以内加载更快。</p>
    </section>

    <div class="split">
      <section class="xy-card section">
        <header class="sec-head">
          <span class="num">03</span>
          <div>
            <h3>聊天背景</h3>
            <p>客服私信页的底图，深色图效果最好；不传就用默认深色。</p>
          </div>
        </header>
        <ImageSlot v-model="model.chat.bg_url" hint="还没有聊天背景" cover />
        <p class="tip">建议 1440×3200 的竖图，JPG 压到 1MB 以内。</p>
      </section>

      <section class="xy-card section">
        <header class="sec-head">
          <span class="num">04</span>
          <div>
            <h3>玩法背景</h3>
            <p>转盘、刮刮乐、潮玩盲盒各自的底图；盲盒皮肤单独选。</p>
          </div>
        </header>
        <a-form-item label="盲盒皮肤">
          <a-radio-group v-model="model.game.box_theme" type="button" size="small">
            <a-radio value="glass">玻璃礼盒</a-radio>
            <a-radio value="kraft">牛皮纸盒</a-radio>
          </a-radio-group>
        </a-form-item>
        <div class="three">
          <div>
            <div class="slot-label">转盘</div>
            <ImageSlot v-model="model.game.wheel_bg_url" hint="转盘背景" cover />
          </div>
          <div>
            <div class="slot-label">刮刮乐</div>
            <ImageSlot v-model="model.game.scratch_bg_url" hint="刮刮乐背景" cover />
          </div>
          <div>
            <div class="slot-label">盲盒</div>
            <ImageSlot v-model="model.game.box_bg_url" hint="盲盒背景" cover />
          </div>
        </div>
      </section>
    </div>

    <section class="xy-card section">
      <header class="sec-head">
        <span class="num">05</span>
        <div>
          <h3>兜底文案</h3>
          <p>这里留空就沿用 8080 旧后台「App 配置」里的 shop_url / notice_tip。</p>
        </div>
      </header>
      <div class="two">
        <a-form-item label="商店链接 shop_url">
          <a-input v-model="model.shop_url" placeholder="https://..." allow-clear />
        </a-form-item>
        <a-form-item label="提示语 notice_tip">
          <a-input v-model="model.notice_tip" placeholder="例如：官方唯一渠道，谨防假冒" allow-clear />
        </a-form-item>
      </div>
    </section>

    <div class="savebar">
      <div>
        <b>发布后 App 下次启动生效</b>
        <span>保存会生成新版本 v{{ ver + 1 }}，已下载的旧图会自动清理。</span>
      </div>
      <a-button type="primary" size="large" :loading="saving" @click="save">保存并发布 v{{ ver + 1 }}</a-button>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Message } from '@arco-design/web-vue'
import { api } from '../api'
import ImageSlot from '../components/ImageSlot.vue'

const appName = ref('xiaoyu')
const ver = ref(0)
const updatedAt = ref('')
const saving = ref(false)

const model = reactive({
  boot: { logo_url: '', logo_fit: 'contain', duration_ms: 2600, show_text: true },
  bg: { portrait_url: '', tablet_url: '' },
  chat: { bg_url: '' },
  game: { wheel_bg_url: '', scratch_bg_url: '', box_bg_url: '', box_theme: 'glass' },
  shop_url: '',
  notice_tip: '',
})

async function load() {
  try {
    const d = await api(`/api/admin/appearance?app_name=${appName.value}`)
    Object.assign(model.boot, d.boot || {})
    Object.assign(model.bg, d.bg || {})
    Object.assign(model.chat, d.chat || {})
    Object.assign(model.game, d.game || {})
    model.shop_url = d.shop_url || ''
    model.notice_tip = d.notice_tip || ''
    ver.value = d.ver || 0
    updatedAt.value = d.updated_at || ''
  } catch (e) {
    Message.error(e.message)
  }
}

async function save() {
  saving.value = true
  try {
    const r = await api(`/api/admin/appearance?app_name=${appName.value}`, {
      method: 'PUT',
      body: JSON.stringify({
        boot: model.boot,
        bg: model.bg,
        chat: model.chat,
        game: model.game,
        shop_url: model.shop_url,
        notice_tip: model.notice_tip,
      }),
    })
    ver.value = r.ver
    updatedAt.value = new Date().toLocaleString('zh-CN', { hour12: false })
    Message.success(`已发布 v${r.ver}，App 下次启动生效`)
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
  padding-bottom: 8px;
}
.hero {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 20px;
  flex-wrap: wrap;
  padding: 22px 24px;
  background:
    radial-gradient(120% 160% at 0% 0%, rgba(46, 107, 255, 0.24), transparent 55%),
    radial-gradient(120% 160% at 100% 0%, rgba(47, 216, 255, 0.12), transparent 50%),
    var(--xy-card);
}
.hero-copy {
  max-width: 620px;
}
.hero-kicker {
  color: #2fd8ff;
  letter-spacing: 0.18em;
  font-size: 11px;
  font-weight: 700;
}
.hero h2 {
  margin: 6px 0 8px;
  font-size: 26px;
  line-height: 1.2;
}
.hero p {
  margin: 0;
  color: var(--xy-sub);
  font-size: 13.5px;
  line-height: 1.7;
}
.hero-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 12px;
  color: var(--xy-sub);
  font-size: 12px;
}
.hero-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 10px;
}
.section {
  padding: 20px 22px;
}
.sec-head {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}
.num {
  flex: none;
  width: 34px;
  height: 34px;
  border-radius: 11px;
  display: grid;
  place-items: center;
  color: #9bd8ff;
  background: rgba(47, 216, 255, 0.1);
  border: 1px solid rgba(47, 216, 255, 0.2);
  font-size: 12px;
  font-weight: 700;
}
.sec-head h3 {
  margin: 0 0 4px;
  font-size: 16px;
}
.sec-head p {
  margin: 0;
  color: var(--xy-sub);
  font-size: 12.5px;
  line-height: 1.6;
}
.boot-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(260px, 0.85fr);
  gap: 20px;
  align-items: start;
}
.boot-form {
  padding-top: 2px;
}
.two {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.split {
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.3fr);
  gap: 14px;
  align-items: start;
}
.three {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.slot-label {
  color: var(--xy-sub);
  font-size: 12px;
  margin-bottom: 6px;
}
.tip {
  margin: 12px 0 0;
  color: var(--xy-sub);
  font-size: 12px;
}
.savebar {
  position: sticky;
  bottom: 10px;
  z-index: 5;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  padding: 14px 18px;
  border-radius: 16px;
  border: 1px solid rgba(47, 216, 255, 0.18);
  background: rgba(10, 16, 28, 0.9);
  box-shadow: 0 18px 40px -20px rgba(0, 0, 0, 0.8);
  backdrop-filter: blur(12px);
}
.savebar b {
  display: block;
  font-size: 13.5px;
}
.savebar span {
  display: block;
  margin-top: 3px;
  color: var(--xy-sub);
  font-size: 11.5px;
}
@media (max-width: 900px) {
  .boot-grid,
  .split,
  .two {
    grid-template-columns: 1fr;
  }
  .three {
    grid-template-columns: 1fr;
  }
  .hero-side {
    align-items: flex-start;
  }
}
@media (max-width: 768px) {
  .hero {
    padding: 18px 16px;
    gap: 14px;
  }
  .hero h2 {
    font-size: 22px;
  }
  .hero-side {
    width: 100%;
  }
  .hero-side .arco-btn {
    width: 100%;
  }
  .section {
    padding: 16px 14px;
  }
  .arco-radio-group {
    flex-wrap: wrap;
  }
  .savebar {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }
  .savebar .arco-btn {
    width: 100%;
  }
}
</style>
