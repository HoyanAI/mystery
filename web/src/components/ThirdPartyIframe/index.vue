<template>
  <div class="third-party-iframe" :style="{ height: height }">
    <div v-loading="loading" class="iframe-container">
      <iframe
        ref="iframeRef"
        :src="iframeUrl"
        frameborder="0"
        width="100%"
        height="100%"
        :sandbox="sandboxAttributes"
        @load="handleLoad"
        @error="handleError"
      ></iframe>
    </div>

    <!-- 错误提示 -->
    <div v-if="error" class="error-container">
      <el-result icon="error" title="加载失败" :sub-title="errorMessage">
        <template #extra>
          <el-button type="primary" @click="reload">重新加载</el-button>
        </template>
      </el-result>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getToken } from '@/utils/auth'

// Props定义
interface Props {
  src: string
  tokenParam?: string
  authType?: string
  height?: string
  autoSendToken?: boolean
  sandbox?: string[]
  userInfo?: any
}

const props = withDefaults(defineProps<Props>(), {
  tokenParam: 'sparkone_token',
  authType: 'sparkone',
  height: '600px',
  autoSendToken: true,
  sandbox: () => ['allow-same-origin', 'allow-scripts', 'allow-forms', 'allow-popups']
})

// Emits定义
const emit = defineEmits<{
  load: [event: Event]
  error: [event: Event]
  tokenSent: [token: string]
  messageReceived: [data: any]
}>()

// 响应式数据
const iframeRef = ref<HTMLIFrameElement>()
const loading = ref(true)
const error = ref(false)
const errorMessage = ref('')
const currentToken = ref('')

// 计算属性
const sandboxAttributes = computed(() => {
  return props.sandbox.join(' ')
})

const iframeUrl = computed(() => {
  if (!props.src || !currentToken.value) {
    return props.src
  }

  try {
    const url = new URL(props.src)
    url.searchParams.set(props.tokenParam, currentToken.value)
    return url.toString()
  } catch (e) {
    console.error('Invalid URL:', props.src)
    return props.src
  }
})

// 方法
const initToken = () => {
  const token = getToken()
  if (token) {
    currentToken.value = token
  } else {
    ElMessage.warning('未获取到有效Token')
  }
}

const handleLoad = (event: Event) => {
  loading.value = false
  error.value = false
  emit('load', event)

  // 自动发送token
  if (props.autoSendToken) {
    setTimeout(() => {
      sendTokenToIframe()
    }, 500)
  }
}

const handleError = (event: Event) => {
  loading.value = false
  error.value = true
  errorMessage.value = '无法加载第三方系统页面，请检查网络连接或联系管理员'
  emit('error', event)
}

const sendTokenToIframe = () => {
  if (!iframeRef.value || !currentToken.value) {
    return
  }

  try {
    // 创建可序列化的用户信息对象
    const serializableUserInfo = props.userInfo ? {
      userId: props.userInfo.userId,
      username: props.userInfo.userName || props.userInfo.username,
      nickname: props.userInfo.nickName || props.userInfo.nickname,
      email: props.userInfo.email,
      phonenumber: props.userInfo.phonenumber,
      deptName: props.userInfo.dept?.deptName || props.userInfo.deptName,
      deptId: props.userInfo.deptId
    } : null

    const message = {
      type: 'SPARKONE_TOKEN',
      token: currentToken.value,
      authType: props.authType,
      userInfo: serializableUserInfo,
      timestamp: Date.now()
    }

    iframeRef.value.contentWindow?.postMessage(message, '*')
    emit('tokenSent', currentToken.value)

    console.log('Token sent to iframe:', {
      type: message.type,
      authType: message.authType,
      tokenLength: currentToken.value.length,
      hasUserInfo: !!serializableUserInfo
    })
  } catch (error) {
    console.error('Failed to send token to iframe:', error)
    ElMessage.error('Token传递失败')
  }
}

const reload = () => {
  loading.value = true
  error.value = false
  if (iframeRef.value) {
    iframeRef.value.src = iframeUrl.value
  }
}

const handleMessage = (event: MessageEvent) => {
  // 基本的安全检查
  if (!event.data || typeof event.data !== 'object') {
    return
  }

  emit('messageReceived', event.data)

  // 处理不同类型的消息
  switch (event.data.type) {
    case 'TOKEN_REQUEST':
      sendTokenToIframe()
      break
    case 'TOKEN_RECEIVED':
      ElMessage.success('Token传递成功')
      break
    case 'AUTH_SUCCESS':
      ElMessage.success('第三方系统认证成功')
      break
    case 'AUTH_ERROR':
      ElMessage.error('第三方系统认证失败: ' + (event.data.message || '未知错误'))
      break
    case 'RESIZE_REQUEST':
      // 处理iframe高度调整请求
      if (event.data.height && typeof event.data.height === 'number') {
        // 可以在这里处理高度调整逻辑
        console.log('Iframe requested height:', event.data.height)
      }
      break
    default:
      console.log('Received message from iframe:', event.data)
  }
}

// 监听器
watch(() => props.src, () => {
  if (props.src) {
    reload()
  }
})

// 生命周期
onMounted(() => {
  initToken()
  window.addEventListener('message', handleMessage)
})

onUnmounted(() => {
  window.removeEventListener('message', handleMessage)
})

// 暴露方法给父组件
defineExpose({
  reload,
  sendToken: sendTokenToIframe,
  getIframe: () => iframeRef.value
})
</script>

<style lang="scss" scoped>
.third-party-iframe {
  position: relative;
  width: 100%;

  .iframe-container {
    width: 100%;
    height: 100%;

    iframe {
      border: 1px solid #e4e7ed;
      border-radius: 4px;
      background-color: #fff;
    }
  }

  .error-container {
    position: absolute;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    background-color: #f5f7fa;
  }
}

// 加载状态样式
:deep(.el-loading-mask) {
  border-radius: 4px;
}
</style>
