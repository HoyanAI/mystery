/**
 * 第三方系统集成配置
 */

export interface ThirdPartySystem {
  key: string
  name: string
  baseUrl: string
  loginPath: string
  tokenParam: string
  authType: string
  description: string
  icon?: string
  enabled: boolean
  sandbox?: string[]
  features?: string[]
}

/**
 * 第三方系统配置列表
 */
export const thirdPartySystems: ThirdPartySystem[] = [
  {
    key: 'custom_system_1',
    name: '客户管理系统',
    baseUrl: 'http://crm-domain',
    loginPath: '/auth/sso',
    tokenParam: 'sparkone_token',
    authType: 'sparkone',
    description: '客户关系管理系统，管理客户信息和销售流程',
    icon: 'user',
    enabled: true,
    sandbox: ['allow-same-origin', 'allow-scripts', 'allow-forms'],
    features: ['客户管理', '销售跟进', '数据分析']
  },
  {
    key: 'custom_system_2',
    name: '项目管理系统',
    baseUrl: 'http://pm-domain',
    loginPath: '/sso/login',
    tokenParam: 'token',
    authType: 'sparkone',
    description: '项目管理和任务协作平台',
    icon: 'folder',
    enabled: true,
    sandbox: ['allow-same-origin', 'allow-scripts', 'allow-forms', 'allow-popups'],
    features: ['项目管理', '任务分配', '进度跟踪']
  },
  {
    key: 'bi_system',
    name: '商业智能系统',
    baseUrl: 'http://bi-domain',
    loginPath: '/dashboard',
    tokenParam: 'auth_token',
    authType: 'sparkone',
    description: '数据分析和商业智能报表系统',
    icon: 'data-analysis',
    enabled: false, // 暂时禁用
    sandbox: ['allow-same-origin', 'allow-scripts'],
    features: ['数据分析', '报表生成', '可视化图表']
  }
]

/**
 * 根据环境获取系统配置
 */
export const getSystemConfig = (systemKey: string): ThirdPartySystem | undefined => {
  return thirdPartySystems.find(system => system.key === systemKey && system.enabled)
}

/**
 * 获取所有启用的系统
 */
export const getEnabledSystems = (): ThirdPartySystem[] => {
  return thirdPartySystems.filter(system => system.enabled)
}

/**
 * 构建完整的iframe URL
 */
export const buildIframeUrl = (systemKey: string, token: string, additionalParams?: Record<string, string>): string => {
  const system = getSystemConfig(systemKey)
  if (!system) {
    throw new Error(`System ${systemKey} not found or disabled`)
  }

  try {
    const url = new URL(system.baseUrl + system.loginPath)

    // 添加token参数
    url.searchParams.set(system.tokenParam, token)

    // 添加认证类型
    url.searchParams.set('auth_type', system.authType)

    // 添加额外参数
    if (additionalParams) {
      Object.entries(additionalParams).forEach(([key, value]) => {
        url.searchParams.set(key, value)
      })
    }

    return url.toString()
  } catch (error) {
    console.error('Failed to build iframe URL:', error)
    throw new Error('Invalid system configuration')
  }
}

/**
 * 验证系统URL是否有效
 */
export const validateSystemUrl = async (systemKey: string): Promise<boolean> => {
  const system = getSystemConfig(systemKey)
  if (!system) {
    return false
  }

  try {
    const response = await fetch(system.baseUrl, {
      method: 'HEAD',
      mode: 'no-cors' // 避免CORS问题
    })
    return true
  } catch (error) {
    console.warn(`System ${systemKey} is not accessible:`, error)
    return false
  }
}

/**
 * 消息类型定义
 */
export enum MessageType {
  TOKEN_REQUEST = 'TOKEN_REQUEST',
  TOKEN_RECEIVED = 'TOKEN_RECEIVED',
  AUTH_SUCCESS = 'AUTH_SUCCESS',
  AUTH_ERROR = 'AUTH_ERROR',
  RESIZE_REQUEST = 'RESIZE_REQUEST',
  RUOYI_TOKEN = 'RUOYI_TOKEN'
}

/**
 * 标准消息格式
 */
export interface StandardMessage {
  type: MessageType
  token?: string
  authType?: string
  userInfo?: any
  message?: string
  data?: any
  timestamp: number
}

/**
 * 创建标准消息
 */
export const createMessage = (type: MessageType, data?: any): StandardMessage => {
  return {
    type,
    timestamp: Date.now(),
    ...data
  }
}

/**
 * 默认的iframe sandbox属性
 */
export const DEFAULT_SANDBOX_ATTRIBUTES = [
  'allow-same-origin',
  'allow-scripts',
  'allow-forms',
  'allow-popups',
  'allow-popups-to-escape-sandbox'
]

/**
 * 安全的iframe sandbox属性（更严格）
 */
export const SECURE_SANDBOX_ATTRIBUTES = [
  'allow-same-origin',
  'allow-scripts',
  'allow-forms'
]
