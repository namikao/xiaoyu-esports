import { createApp } from 'vue'
import ArcoVue from '@arco-design/web-vue'
import '@arco-design/web-vue/dist/arco.css'
import './style.css'
import App from './App.vue'
import router from './router'

document.body.setAttribute('arco-theme', 'dark')

createApp(App).use(ArcoVue).use(router).mount('#app')
