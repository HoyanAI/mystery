import request from '@/utils/request'

export interface ProfileUser {
  userId: number
  userName: string
  nickName: string
  avatar: string
  email: string
  phonenumber: string
  sex?: string
}

export interface ProfileVo {
  user: ProfileUser
  roleGroup: string
  postGroup: string
}

export function getProfile() {
  return request({ url: '/system/user/profile', method: 'get' })
}

export function updateProfile(data: Partial<ProfileUser>) {
  return request({ url: '/system/user/profile', method: 'put', data })
}

export function updatePwd(oldPassword: string, newPassword: string) {
  return request({
    url: '/system/user/profile/updatePwd',
    method: 'put',
    headers: { isEncrypt: true },
    params: { oldPassword, newPassword }
  })
}
