import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'
import { getToken } from '../utils/auth'
import { useUserStore } from '../stores/user'

const service = axios.create({ baseURL: '/api', timeout: 15000 })

function sessionChanged(config) {
  return !config?.anonymous && config?.sessionToken !== getToken()
}

function reportFailure(config, code, message) {
  if (sessionChanged(config)) return
  if (code === 401 && !config.anonymous && config.sessionToken) {
    ElMessage.error(message || '登录已过期')
    useUserStore().reset()
    router.replace('/login')
  } else {
    ElMessage.error(message || '请求失败')
  }
}

service.interceptors.request.use((config) => {
  config.anonymous = config.url === '/auth/login'
  config.sessionToken = config.anonymous ? '' : getToken()
  if (config.sessionToken) config.headers.Authorization = `Bearer ${config.sessionToken}`
  return config
})

service.interceptors.response.use(
  (response) => {
    if (sessionChanged(response.config)) throw new axios.CanceledError('会话已变更')
    const body = response.data
    if (body instanceof Blob) return body
    if (body?.code !== 200) {
      reportFailure(response.config, body?.code, body?.message)
      return Promise.reject(new Error(body?.message || '请求失败'))
    }
    return body.data
  },
  (error) => {
    if (!axios.isCancel(error)) {
      reportFailure(error.config || {}, error.response?.status,
        error.response?.data?.message || error.message || '网络异常')
    }
    return Promise.reject(error)
  }
)

export default service
