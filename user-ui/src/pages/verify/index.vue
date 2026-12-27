<template>
  <div class="verify-page">
    <SurfaceCard v-if="status === 'pending'" tier="lowest" class="state-card">
      <van-empty image="search" description="资料审核中，审核结果会在个人中心显示" />
      <van-button round block @click="router.replace('/profile')">返回个人中心</van-button>
    </SurfaceCard>

    <SurfaceCard v-else-if="status === 'verified'" tier="lowest">
      <SectionHeader title="已完成实名认证" />
      <van-cell-group :border="false">
        <van-cell title="姓名" :value="profile?.realName || '—'" />
        <van-cell title="身份证号" :value="profile?.idCard || '—'" />
        <van-cell title="所在城市" :value="profile?.city || '—'" />
      </van-cell-group>
      <p class="hint">认证通过后资料不能再修改</p>
    </SurfaceCard>

    <SurfaceCard v-else-if="examRequired" tier="lowest" class="state-card">
      <van-empty image="search" description="先通过通识考试，才能提交实名认证" />
      <van-button round block type="primary" @click="router.push('/exams/global')">去考试</van-button>
    </SurfaceCard>

    <template v-else>
      <van-notice-bar
        v-if="status === 'rejected'"
        class="reject-notice"
        wrapable
        :scrollable="false"
        left-icon="warning-o"
        :text="`驳回原因：${profile?.authRejectReason || '—'}，请修改后重新提交`"
      />

      <van-form @submit="handleSubmit">
        <SurfaceCard tier="lowest">
          <SectionHeader title="认证资料" subtitle="驳回后可更正身份证号。审核中或认证通过后不能修改。" />
          <van-cell-group :border="false">
            <van-field
              v-model="form.realName"
              name="realName"
              label="真实姓名"
              maxlength="20"
              placeholder="请输入身份证上的姓名"
              :rules="[
                { required: true, message: '请输入真实姓名' },
                { validator: isRealName, message: '姓名需 2 到 20 字' }
              ]"
            />
            <van-field
              v-model="form.idCard"
              name="idCard"
              label="身份证号"
              maxlength="18"
              placeholder="18 位身份证号"
              :rules="[
                { required: true, message: '请输入身份证号' },
                { validator: isIdCard, message: '身份证号不正确' }
              ]"
            />
            <van-field
              v-model="form.city"
              name="city"
              label="所在城市"
              maxlength="30"
              placeholder="例如：杭州"
              :rules="[{ required: true, message: '请输入所在城市' }]"
            />
          </van-cell-group>
        </SurfaceCard>

        <SurfaceCard tier="lowest" class="commitment-card">
          <SectionHeader title="承诺书" />
          <div class="commitment-text">
            <p v-for="(line, i) in COMMITMENT" :key="i">{{ line }}</p>
          </div>
          <van-checkbox v-model="form.accepted" shape="square">我已阅读并同意</van-checkbox>
        </SurfaceCard>

        <van-button round block type="primary" native-type="submit" :loading="loading" :disabled="!form.accepted">
          提交认证
        </van-button>
      </van-form>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'
import { useAuthStore } from '@/stores/auth'
import { submitAuthProfile } from '@/api/visitor'
import { isIdCard, isRealName } from '@/utils/validate'

const COMMITMENT = [
  '本人承诺所提供的姓名、身份证号、所在城市等个人信息真实、准确、有效，如有虚假愿意承担相应后果。',
  '本人承诺严格遵守暗访保密要求，不向任何人透露自己的访问员身份和任务内容。',
  '本人承诺不泄露任务涉及的门店信息、客户信息及相关商业资料，不擅自传播任务过程中获得的任何内容。',
  '本人承诺如实记录现场情况，不编造、不篡改、不遗漏，按要求提交问卷和附件。'
]

const router = useRouter()
const authStore = useAuthStore()
const loading = ref(false)

const profile = computed(() => authStore.userInfo)
const status = computed(() => profile.value?.authStatus)
const examRequired = computed(() => !!profile.value?.examRequired)

// 缓存的旧资料可能还写着“要先考试”，进页面先刷新
onMounted(() => {
  authStore.fetchUserInfo().catch(() => {})
})

const form = reactive({
  realName: profile.value?.realName || '',
  idCard: '',
  city: profile.value?.city || '',
  accepted: false
})

async function handleSubmit() {
  if (!form.accepted) {
    showToast('请先阅读并同意承诺书')
    return
  }
  loading.value = true
  try {
    await submitAuthProfile({
      realName: form.realName.trim(),
      idCard: form.idCard.trim().toUpperCase(),
      city: form.city.trim(),
      commitmentAccepted: true
    })
    showToast('提交成功，等待审核')
    await authStore.fetchUserInfo().catch(() => {})
    router.replace('/profile')
  } catch (e: any) {
    showToast(e.message || '提交失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.verify-page,
.verify-page :deep(.van-form) {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
}
.reject-notice {
  border-radius: var(--radius-md);
  color: var(--color-danger);
  background: var(--color-danger-soft);
}
.commitment-text {
  max-height: 240px;
  overflow-y: auto;
  margin-bottom: var(--space-4);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--surface-container-low);
  font-size: var(--fs-small);
  line-height: var(--lh-normal);
  color: var(--text-secondary);
}
.commitment-text p {
  margin: 0 0 var(--space-2);
}
.hint {
  margin: var(--space-3) 0 0;
  font-size: var(--fs-meta);
  color: var(--text-muted);
}
@media (max-width: 767px) {
  .verify-page { padding: var(--space-3); gap: var(--space-3); }
  .verify-page :deep(.van-form) { gap: var(--space-3); }
}
</style>
