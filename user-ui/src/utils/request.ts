import axios, { type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import { showToast } from 'vant'
import { useAuthStore } from '@/stores/auth'
import router from '@/router'
import { encryptBase64, encryptWithAes, generateAesKey, decryptWithAes, decryptBase64 } from '@/utils/crypto'
import { encrypt, decrypt } from '@/utils/jsencrypt'
import { resolveTenantCode } from '@/utils/tenant'

const encryptHeader = 'encrypt-key'
const CLIENT_ID = import.meta.env.VITE_APP_CLIENT_ID as string
const ENCRYPT_ENABLED = import.meta.env.VITE_APP_ENCRYPT === 'true'

const request = axios.create({
  baseURL: import.meta.env.VITE_APP_BASE_API || '',
  timeout: 30000
})

request.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const authStore = useAuthStore()
  const isToken = (config.headers as any)?.isToken === false
  const isEncrypt = (config.headers as any)?.isEncrypt === 'true' || (config.headers as any)?.isEncrypt === true

  if (CLIENT_ID) {
    config.headers['clientid'] = CLIENT_ID
  }
  if (authStore.token && !isToken) {
    config.headers['Authorization'] = `Bearer ${authStore.token}`
  }

  // localhost 没有子域名可供 Vite 代理解析租户，开发时允许使用控制台写入的
  // tenantCodeOverride（例如 root）作为请求头。生产环境仍由域名/Nginx 统一注入。
  const isLocalDev = import.meta.env.DEV && ['localhost', '127.0.0.1', '::1'].includes(window.location.hostname)
  if (isLocalDev && !config.headers['X-Tenant-Code']) {
    const tenantCode = resolveTenantCode()
    if (tenantCode) config.headers['X-Tenant-Code'] = tenantCode
  }

  if (ENCRYPT_ENABLED && isEncrypt && (config.method === 'post' || config.method === 'put')) {
    const aesKey = generateAesKey()
    config.headers[encryptHeader] = encrypt(encryptBase64(aesKey)) as string
    config.data = typeof config.data === 'object'
      ? encryptWithAes(JSON.stringify(config.data), aesKey)
      : encryptWithAes(config.data, aesKey)
  }

  if (config.data instanceof FormData) {
    delete config.headers['Content-Type']
  }
  return config
})

request.interceptors.response.use(
  response => {
    if (ENCRYPT_ENABLED) {
      const keyStr = response.headers[encryptHeader]
      if (keyStr) {
        const base64Str = decrypt(keyStr) as string
        const aesKey = decryptBase64(base64Str.toString())
        const decryptData = decryptWithAes(response.data, aesKey)
        response.data = JSON.parse(decryptData)
      }
    }
    const res = response.data
    if (response.request?.responseType === 'blob' || response.request?.responseType === 'arraybuffer') {
      return res
    }
    if (res.code !== undefined && res.code !== 200) {
      if (res.code === 401) {
        const authStore = useAuthStore()
        authStore.logout()
        router.push('/login')
      } else {
        showToast(res.msg || '请求失败')
      }
      return Promise.reject(new Error(res.msg || '请求失败'))
    }
    return res
  },
  error => {
    if (error.response?.status === 401) {
      const authStore = useAuthStore()
      authStore.logout()
      router.push('/login')
    }
    showToast(error.message || '网络异常')
    return Promise.reject(error)
  }
)

export default request as unknown as {
  (config: AxiosRequestConfig): Promise<any>
}
