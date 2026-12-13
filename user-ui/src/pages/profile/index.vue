<template>
  <div class="profile-page">
    <!-- 用户卡片 -->
    <section class="user-hero">
      <div class="avatar-big">
        <van-image
          v-if="profile?.user?.avatar"
          round
          width="80"
          height="80"
          :src="profile.user.avatar"
          fit="cover"
        />
        <div v-else class="avatar-fallback">{{ initial }}</div>
      </div>
      <div class="user-info">
        <h1>{{ profile?.user?.nickName || profile?.user?.userName || '—' }}</h1>
        <p class="user-id">@{{ profile?.user?.userName || '' }}</p>
        <div class="user-tags">
          <span v-if="profile?.roleGroup" class="tag tag-primary">{{ profile.roleGroup }}</span>
          <span v-if="profile?.postGroup" class="tag tag-muted">{{ profile.postGroup }}</span>
        </div>
      </div>
      <div class="user-actions">
        <button class="btn ghost" @click="showEdit = true">编辑资料</button>
        <button class="btn ghost" @click="showPwd = true">修改密码</button>
        <button class="btn danger" @click="handleLogout">退出登录</button>
      </div>
    </section>

    <!-- 编辑资料弹窗 -->
    <van-popup v-model:show="showEdit" position="bottom" round closeable>
      <div class="popup-form">
        <h3>编辑资料</h3>
        <van-cell-group inset>
          <van-field v-model="editForm.nickName" label="昵称" placeholder="请输入昵称" />
          <van-field v-model="editForm.email" label="邮箱" placeholder="请输入邮箱" />
          <van-field v-model="editForm.phonenumber" label="手机" placeholder="请输入手机号" />
        </van-cell-group>
        <van-button type="primary" block round @click="handleSaveProfile" :loading="savingProfile" style="margin-top: 16px">
          保存
        </van-button>
      </div>
    </van-popup>

    <!-- 修改密码弹窗 -->
    <van-popup v-model:show="showPwd" position="bottom" round closeable>
      <div class="popup-form">
        <h3>修改密码</h3>
        <van-cell-group inset>
          <van-field v-model="pwdForm.oldPassword" type="password" label="旧密码" placeholder="请输入旧密码" />
          <van-field v-model="pwdForm.newPassword" type="password" label="新密码" placeholder="请输入新密码" />
          <van-field v-model="pwdForm.confirm" type="password" label="确认" placeholder="再次输入新密码" />
        </van-cell-group>
        <van-button type="primary" block round @click="handleChangePwd" :loading="savingPwd" style="margin-top: 16px">
          确认修改
        </van-button>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getProfile, updateProfile, updatePwd, type ProfileVo } from '@/api/profile'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const authStore = useAuthStore()

const profile = ref<ProfileVo | null>(null)

const showEdit = ref(false)
const showPwd = ref(false)
const savingProfile = ref(false)
const savingPwd = ref(false)

const editForm = reactive({
  nickName: '',
  email: '',
  phonenumber: ''
})
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirm: ''
})

const initial = computed(() => {
  const n = profile.value?.user?.nickName || profile.value?.user?.userName || 'U'
  return String(n).slice(0, 1).toUpperCase()
})

async function loadAll() {
  const [p] = await Promise.allSettled([getProfile()])
  if (p.status === 'fulfilled') {
    profile.value = (p.value as any).data
    editForm.nickName = profile.value?.user?.nickName || ''
    editForm.email = profile.value?.user?.email || ''
    editForm.phonenumber = profile.value?.user?.phonenumber || ''
  }
}

async function handleSaveProfile() {
  savingProfile.value = true
  try {
    await updateProfile({
      nickName: editForm.nickName,
      email: editForm.email,
      phonenumber: editForm.phonenumber
    })
    showToast('已保存')
    showEdit.value = false
    await loadAll()
  } catch (e: any) {
    showToast(e.message || '保存失败')
  } finally {
    savingProfile.value = false
  }
}

async function handleChangePwd() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    showToast('请填写完整')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirm) {
    showToast('两次密码不一致')
    return
  }
  savingPwd.value = true
  try {
    await updatePwd(pwdForm.oldPassword, pwdForm.newPassword)
    showToast('密码已修改')
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirm = ''
    showPwd.value = false
  } catch (e: any) {
    showToast(e.message || '修改失败')
  } finally {
    savingPwd.value = false
  }
}

function handleLogout() {
  authStore.logout()
  router.replace('/login')
}

onMounted(() => {
  loadAll()
})
</script>

<style scoped>
.profile-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
}

/* User Hero */
.user-hero {
  display: grid;
  grid-template-columns: auto 1fr auto;
  gap: 24px;
  align-items: center;
  padding: 32px;
  background: var(--surface-container-lowest);
  border-radius: var(--radius-xl);
  box-shadow: var(--elev-1);
}
.avatar-big { flex-shrink: 0; }
.avatar-fallback {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  background: var(--color-primary);
  color: var(--color-on-primary);
  display: grid;
  place-items: center;
  font-size: var(--fs-h1);
  font-weight: 700;
}
.user-info { min-width: 0; }
.user-info h1 {
  font-size: var(--fs-h2);
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.01em;
  margin: 0;
}
.user-id { font-size: var(--fs-meta); color: var(--text-muted); margin: 4px 0 10px; }
.user-tags { display: flex; gap: 6px; flex-wrap: wrap; }
.tag {
  font-size: var(--fs-caption);
  padding: 3px 10px;
  border-radius: var(--radius-full);
  font-weight: 500;
}
.tag-primary { background: var(--color-primary-soft); color: var(--color-primary); }
.tag-muted { background: var(--surface-container); color: var(--text-muted); }

.user-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.btn {
  height: 36px;
  padding: 0 18px;
  border: 0;
  border-radius: var(--radius-full);
  font-size: var(--fs-meta);
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
}
.btn.ghost { background: var(--surface-container-low); color: var(--text-primary); }
.btn.danger { background: var(--color-danger-soft); color: var(--color-danger); }
@media (hover: hover) {
  .btn.ghost:hover { background: var(--surface-container); }
  .btn.danger:hover { background: var(--color-danger-soft); filter: brightness(0.95); }
}

/* Popup forms */
.popup-form {
  padding: 28px 20px 24px;
}
.popup-form h3 {
  font-size: var(--fs-lead);
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 16px;
}

@media (max-width: 1023px) {
  .user-hero {
    grid-template-columns: auto 1fr;
    gap: 16px;
  }
  .user-actions {
    grid-column: 1 / -1;
    flex-direction: row;
    flex-wrap: wrap;
  }
}
@media (max-width: 767px) {
  .profile-page { gap: 12px; padding: 12px; }
  .user-hero { padding: 20px; }
  .user-info h1 { font-size: var(--fs-h3); overflow-wrap: anywhere; }
  .btn { height: var(--touch-min); flex: 1; padding: 0 12px; }
  .avatar-big { width: 60px; }
  .avatar-fallback { width: 60px; height: 60px; font-size: var(--fs-h2); }
}
</style>
