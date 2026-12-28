<template>
  <div class="exam-page">
    <van-button class="back-button" icon="arrow-left" round size="small" @click="goBack">返回</van-button>
    <van-loading v-if="loading && !exam" class="loading" vertical>加载中</van-loading>
    <van-empty v-else-if="!exam" :description="loadError || '考试不存在'">
      <van-button round size="small" @click="load">重试</van-button>
    </van-empty>

    <template v-else>
      <SurfaceCard tier="lowest">
        <SectionHeader :title="exam.paperName" :subtitle="subtitle">
          <template #actions>
            <van-tag :type="examStateTag(exam.state)" plain round>{{ examStateText[exam.state] }}</van-tag>
          </template>
        </SectionHeader>
        <van-cell-group :border="false">
          <van-cell v-if="exam.tenantName" title="品牌" :value="exam.tenantName" />
          <van-cell v-if="exam.roundName" title="轮次" :value="exam.roundName" />
          <van-cell title="题数" :value="`${exam.questionCount} 题`" />
          <van-cell title="及格要求" :value="passRequirementText(exam.passRate)" />
          <van-cell title="考试次数" :value="attemptsText(exam.maxAttempts, exam.usedAttempts)" />
        </van-cell-group>
      </SurfaceCard>

      <SurfaceCard v-if="materials.length" tier="lowest">
        <SectionHeader title="培训材料" :subtitle="`已看 ${progress.viewed}/${progress.total}，看完全部材料才能开始考试`" />
        <van-cell-group :border="false">
          <van-cell
            v-for="m in materials"
            :key="String(m.materialId)"
            :title="m.title"
            :label="`${m.kind === 'video' ? '视频' : 'PDF'} · ${fileSizeText(m.fileSize)}`"
            is-link
            @click="openViewer(m)"
          >
            <template #value>
              <van-tag :type="m.viewed ? 'success' : 'warning'" plain round>{{ m.viewed ? '已看' : '未看' }}</van-tag>
            </template>
          </van-cell>
        </van-cell-group>
      </SurfaceCard>

      <div class="actions">
        <p v-if="actions.hint" class="hint" :class="{ warn: actions.primary?.disabled }">{{ actions.hint }}</p>
        <van-button
          v-if="actions.primary"
          round
          block
          type="primary"
          :loading="acting"
          :disabled="actions.primary.disabled || acting"
          @click="run(actions.primary)"
        >
          {{ actions.primary.label }}
        </van-button>
        <van-button v-if="actions.secondary" round block plain :disabled="acting" @click="run(actions.secondary)">
          {{ actions.secondary.label }}
        </van-button>
      </div>
    </template>

    <van-popup v-model:show="viewerShow" position="bottom" class="viewer-popup" :close-on-click-overlay="false" @closed="current = null">
      <div class="viewer-bar">
        <span class="viewer-title">{{ current?.title }}</span>
        <van-button size="small" round plain @click="closeViewer">关闭</van-button>
      </div>
      <div class="viewer-body">
        <GsExamMaterial v-if="current && viewerShow" :key="String(current.materialId)" :target="target" :material="current" :on-viewed="markViewed" />
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import SurfaceCard from '@/components/common/SurfaceCard.vue'
import SectionHeader from '@/components/common/SectionHeader.vue'
import GsExamMaterial from '@/components/gs/GsExamMaterial.vue'
import { claimExam, confirmMaterialViewed, getExam, startExam, type ExamMaterialVo, type ExamVo } from '@/api/exam'
import { useAuthStore } from '@/stores/auth'
import {
  attemptsText, examActions, examStateTag, examStateText, fileSizeText, needVerifyAfterExam,
  passRequirementText, viewedCount, type ExamAction
} from '@/utils/exam'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const target = String(route.params.target)

const exam = ref<ExamVo | null>(null)
const loading = ref(false)
const loadError = ref('')
const acting = ref(false)
const viewerShow = ref(false)
const current = ref<ExamMaterialVo | null>(null)
const sessionVersion = authStore.sessionVersion
let active = true

function isCurrent() {
  return active && authStore.sessionVersion === sessionVersion
}

const materials = computed(() => exam.value?.materials || [])
const progress = computed(() => viewedCount({ materials: materials.value }))
const subtitle = computed(() => (target === 'global' ? '通识考试' : exam.value?.tenantName))
const actions = computed(() => examActions(exam.value!, needVerifyAfterExam(authStore.userInfo?.authStatus)))

async function load() {
  if (!isCurrent() || loading.value) return
  loading.value = true
  loadError.value = ''
  try {
    const res = await getExam(target, true)
    if (!isCurrent()) return
    exam.value = (res.data as ExamVo) || null
    // 通识考试通过后实名要求会变，刷新一次个人信息
    if (target === 'global' && exam.value?.state === 'passed') await authStore.fetchUserInfo().catch(() => {})
  } catch (e: any) {
    if (!isCurrent()) return
    exam.value = null
    loadError.value = e?.message || '考试加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function goBack() {
  router.replace('/')
}

function openViewer(m: ExamMaterialVo) {
  current.value = m
  viewerShow.value = true
}

async function markViewed(id: string | number) {
  if (!isCurrent()) return
  await confirmMaterialViewed(target, id)
  if (!isCurrent()) return
  const m = materials.value.find(x => String(x.materialId) === String(id))
  if (m) m.viewed = true
}

function closeViewer() {
  viewerShow.value = false
}

async function begin() {
  const res = await startExam(target)
  if (isCurrent()) router.push(`/exams/attempts/${res.data.attemptId}`)
}

async function run(a: ExamAction) {
  if (!isCurrent() || !exam.value || acting.value || a.disabled) return
  acting.value = true
  try {
    switch (a.kind) {
      case 'start':
      case 'retry':
        await begin()
        break
      case 'continue':
        if (exam.value.attemptId !== undefined && exam.value.attemptId !== null) router.push(`/exams/attempts/${exam.value.attemptId}`)
        else await begin()
        break
      case 'result':
        router.push(`/exams/attempts/${exam.value.lastAttemptId}/result`)
        break
      case 'claim':
        await claimExam(target)
        if (!isCurrent()) return
        showToast('已领取免考资格')
        await load()
        break
      case 'verify':
        await authStore.fetchUserInfo().catch(() => {})
        if (!isCurrent()) return
        router.push('/verify')
        break
    }
  } catch (e: any) {
    if (!isCurrent()) return
    showToast(e?.message || '操作失败，请重试')
    // 状态可能已变化（例如别处已交卷），重新读取
    if (a.kind !== 'result' && a.kind !== 'verify') await load()
  } finally {
    acting.value = false
  }
}

onMounted(load)
watch(() => authStore.sessionVersion, () => {
  exam.value = null
  viewerShow.value = false
  current.value = null
}, { flush: 'sync' })
onBeforeUnmount(() => { active = false })
</script>

<style scoped>
.exam-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-3);
  padding-bottom: calc(var(--space-6) + env(safe-area-inset-bottom));
}
.back-button { align-self: flex-start; }
.loading { padding: var(--space-8) 0; }
.actions { display: flex; flex-direction: column; gap: var(--space-3); }
.hint { margin: 0; font-size: var(--fs-small); color: var(--text-secondary); text-align: center; }
.hint.warn { color: var(--color-warning); }
.viewer-popup { height: 100%; display: flex; flex-direction: column; background: var(--surface); }
.viewer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-3);
  background: var(--surface-container-lowest);
  box-shadow: var(--elev-1);
}
.viewer-title { flex: 1; min-width: 0; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.viewer-body { flex: 1; overflow-y: auto; padding: var(--space-3); -webkit-overflow-scrolling: touch; }
@media (min-width: 768px) {
  .exam-page { max-width: 720px; margin: 0 auto; padding: var(--space-5); }
}
</style>
