<template>
  <div class="exam-global-page" v-loading="loading && !paper">
    <el-skeleton v-if="loading && !paper" animated :rows="4" />
    <el-empty v-else-if="!paper" description="没有查到通识考试试卷，或没有查看权限" />
    <template v-else>
      <SurfaceCard v-if="editing" tier="lowest" class="paper-card">
        <PaperEditor ref="editorRef" scope="global" :paper-id="paper.paperId" @close="editing = false" @changed="load" />
      </SurfaceCard>
      <div v-show="!editing">
        <SurfaceCard tier="lowest" class="status-card">
          <div class="status-header">
            <div class="status-main">
              <h1>{{ paper.paperName }}</h1>
              <el-tag :type="effective ? 'success' : 'info'">{{ effective ? '生效中' : '未生效' }}</el-tag>
              <span class="status-meta">{{ paper.status === '0' ? '已启用' : '已停用' }}</span>
              <span class="status-meta">{{ paper.latestVersionNo > 0 ? '当前版本 v' + paper.latestVersionNo : '未发布' }}</span>
              <el-tag v-if="paper.latestVersionNo > 0 && paper.changed" type="warning" size="small">有未发布修改</el-tag>
            </div>
            <div class="status-actions">
              <el-button v-hasPermi="['gs:examGlobal:publish']" @click="toggleStatus">
                {{ paper.status === '0' ? '停用' : '启用' }}
              </el-button>
              <el-button type="primary" :icon="canEdit ? Edit : View" @click="editing = true">{{ canEdit ? '编辑试卷' : '查看试卷' }}</el-button>
            </div>
          </div>
          <div class="status-summary">
            <template v-if="summary">
              <span v-if="!paper.latestVersionNo" class="status-meta">草稿概况</span>
              <span>共 <strong>{{ summary.questionCount }}</strong> 题</span>
              <span>及格线 <strong>{{ summary.passRate }}%</strong></span>
              <span>{{ summary.maxAttempts ? '最多 ' + summary.maxAttempts + ' 次' : '次数不限' }}</span>
              <span>培训材料 <strong>{{ summary.materialCount }}</strong> 份</span>
            </template>
            <div class="status-desc">
              <span class="i-solar-info-circle-linear" aria-hidden="true" />
              {{ effectText }} 已认证或已通过的访问员无需重考。
            </div>
          </div>
        </SurfaceCard>
        <SurfaceCard tier="lowest" class="paper-card">
          <PaperRecords :key="String(paper.latestVersionNo)" scope="global" :paper-id="paper.paperId" :latest-version-no="paper.latestVersionNo" />
        </SurfaceCard>
      </div>
    </template>
  </div>
</template>

<script setup name="GsExamGlobal" lang="ts">
import { computed, onMounted, ref } from 'vue';
import { Edit, View } from '@element-plus/icons-vue';
import { onBeforeRouteLeave } from 'vue-router';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import modal from '@/plugins/modal';
import { checkPermi } from '@/utils/permission';
import { getExamPaper, listExamPapers, listExamVersions, updateExamPaperStatus } from '@/api/gs/exam';
import type { ExamPaperVO, ExamVersionVO } from '@/api/gs/exam/types';
import { ask } from '../common/confirm';
import PaperEditor from '../exam/PaperEditor.vue';
import PaperRecords from '../exam/PaperRecords.vue';

const loading = ref(false);
const paper = ref<ExamPaperVO>();
const editing = ref(false);
const canEdit = computed(() => checkPermi(['gs:examGlobal:edit']));
const effective = computed(() => paper.value?.status === '0' && paper.value.latestVersionNo > 0);
const summary = ref<Pick<ExamVersionVO, 'questionCount' | 'materialCount' | 'passRate' | 'maxAttempts'>>();
const editorRef = ref<InstanceType<typeof PaperEditor>>();

const load = async () => {
  loading.value = true;
  try {
    const current = (await listExamPapers('global')).data?.[0];
    paper.value = current;
    summary.value = undefined;
    if (!current) return;
    if (current.latestVersionNo > 0) {
      summary.value = (await listExamVersions('global', current.paperId)).data?.find((v) => v.versionNo === current.latestVersionNo);
    } else {
      const draft = (await getExamPaper('global', current.paperId)).data;
      summary.value = { questionCount: draft.questions?.length ?? 0, materialCount: draft.materials?.length ?? 0, passRate: draft.passRate, maxAttempts: draft.maxAttempts };
    }
  } finally {
    loading.value = false;
  }
};

const effectText = computed(() => {
  const p = paper.value;
  if (!p) return '';
  if (p.latestVersionNo <= 0) return '尚未发布试卷，新访问员可直接提交实名认证。';
  return p.status === '0' ? '正在生效：新访问员通过考试后才能提交实名认证。' : '已停用：新访问员不用考试，可以直接提交实名认证。';
});

const toggleStatus = async () => {
  const p = paper.value;
  if (!p) return;
  const enable = p.status !== '0';
  const tip = enable
    ? '启用后，已发布的试卷会生效：新注册的访问员必须通过考试才能提交实名认证。'
    : '停用后，新注册的访问员不用考试，可以直接提交实名认证。';
  if (!(await ask(modal.confirm(tip + '确认' + (enable ? '启用' : '停用') + '吗？')))) return;
  await updateExamPaperStatus('global', p.paperId, enable ? '0' : '1');
  modal.msgSuccess(enable ? '已启用' : '已停用');
  await load();
};

onBeforeRouteLeave(async () => (await editorRef.value?.confirmLeave()) ?? true);
onMounted(load);
</script>

<style scoped>
.status-card, .paper-card { padding: var(--space-4); }
.status-card { margin-bottom: var(--space-3); }
.status-header, .status-main, .status-actions, .status-summary { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-3); }
.status-header { justify-content: space-between; }
.status-main h1 { margin: 0; font-size: var(--fs-page-title); line-height: var(--lh-page-title); overflow-wrap: anywhere; }
.status-meta, .status-desc { color: var(--text-muted); font-size: var(--fs-meta); }
.status-actions :deep(.el-button + .el-button) { margin-inline-start: 0; }
.status-summary { border-top: 1px solid var(--el-border-color-lighter); padding-top: var(--space-3); margin-top: var(--space-3); font-size: var(--fs-meta); }
.status-summary > span { padding-inline-end: var(--space-3); border-inline-end: 1px solid var(--el-border-color-lighter); }
.status-desc { display: flex; align-items: center; gap: var(--space-2); flex: 1; min-width: 220px; justify-content: flex-end; }
@media (max-width: 768px) {
  .status-desc { flex-basis: 100%; justify-content: flex-start; min-width: 0; }
}
</style>
