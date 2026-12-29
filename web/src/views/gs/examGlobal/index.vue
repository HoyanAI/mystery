<template>
  <div class="exam-global-page">
    <PageHeader title="通识考试" subtitle="访问员注册后必须先通过的平台级考试，全平台只有一份试卷" />
    <el-alert
      type="info"
      show-icon
      :closable="false"
      class="mb-2"
      title="启用且已发布后，新注册的访问员通过考试才能提交实名认证；停用则放行，不用考试。已认证的老访问员不受影响，试卷换版后也不要求重考。"
    />
    <el-skeleton v-if="loading && !paper" animated :rows="4" />
    <el-empty v-else-if="!paper" description="没有查到通识考试试卷，或没有查看权限" />
    <template v-else>
      <SurfaceCard tier="lowest" class="status-card">
        <div class="status-main">
          <strong>{{ paper.paperName }}</strong>
          <el-tag :type="paper.status === '0' ? 'success' : 'info'">{{ paper.status === '0' ? '启用' : '停用' }}</el-tag>
          <el-tag type="info">{{ paper.latestVersionNo > 0 ? 'v' + paper.latestVersionNo : '未发布' }}</el-tag>
          <el-tag v-if="paper.latestVersionNo > 0 && paper.changed" type="warning">有未发布修改</el-tag>
        </div>
        <div class="status-desc">{{ effectText }}</div>
        <el-button v-hasPermi="['gs:examGlobal:publish']" :type="paper.status === '0' ? 'warning' : 'success'" @click="toggleStatus">
          {{ paper.status === '0' ? '停用' : '启用' }}
        </el-button>
      </SurfaceCard>

      <SurfaceCard tier="lowest" class="paper-card">
        <el-tabs v-model="tab">
          <el-tab-pane label="试卷设置" name="paper">
            <PaperEditor ref="editorRef" scope="global" :paper-id="paper.paperId" hide-close @changed="load" />
          </el-tab-pane>
          <el-tab-pane label="记录与统计" name="records" lazy>
            <PaperRecords :key="String(paper.latestVersionNo)" scope="global" :paper-id="paper.paperId" :latest-version-no="paper.latestVersionNo" />
          </el-tab-pane>
        </el-tabs>
      </SurfaceCard>
    </template>
  </div>
</template>

<script setup name="GsExamGlobal" lang="ts">
import { computed, onMounted, ref } from 'vue';
import { onBeforeRouteLeave } from 'vue-router';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import modal from '@/plugins/modal';
import { listExamPapers, updateExamPaperStatus } from '@/api/gs/exam';
import type { ExamPaperVO } from '@/api/gs/exam/types';
import { ask } from '../common/confirm';
import PaperEditor from '../exam/PaperEditor.vue';
import PaperRecords from '../exam/PaperRecords.vue';

const loading = ref(false);
const paper = ref<ExamPaperVO>();
const tab = ref('paper');
const editorRef = ref<InstanceType<typeof PaperEditor>>();

const load = async () => {
  loading.value = true;
  try {
    paper.value = (await listExamPapers('global')).data?.[0];
  } finally {
    loading.value = false;
  }
};

const effectText = computed(() => {
  const p = paper.value;
  if (!p) return '';
  if (p.latestVersionNo <= 0) return '还没有发布过试卷，目前不会拦截新访问员。';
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
.status-card,
.paper-card { padding: var(--space-4); }
.status-card { margin-bottom: var(--space-3); display: flex; align-items: center; gap: var(--space-4); flex-wrap: wrap; }
.status-main { display: flex; align-items: center; gap: 8px; font-size: 16px; }
.status-desc { flex: 1; min-width: 240px; color: var(--text-muted); font-size: 13px; }
</style>
