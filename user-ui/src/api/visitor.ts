import request from '@/utils/request'

export interface AuthProfileData {
  realName: string
  idCard: string
  city: string
  commitmentAccepted: boolean
}

/** 提交认证资料（状态为已注册或已驳回时可提交，成功后变为待审核） */
export function submitAuthProfile(data: AuthProfileData) {
  return request({
    url: '/gs/m/auth-profile',
    method: 'post',
    headers: { isEncrypt: true, repeatSubmit: false },
    data
  })
}
