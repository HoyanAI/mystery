<template>
  <div v-if="latestVersionNo > 0" class="impact-summary" role="status">
    <el-tooltip content="编辑只保存草稿，发布后才会生成新版本。">
      <span tabindex="0">发布影响 <el-icon><InfoFilled /></el-icon></span>
    </el-tooltip>
    <span v-if="loading">正在核对关联轮次…</span>
    <template v-else-if="failed">
      <span>暂时无法核对轮次。</span>
      <el-button link type="primary" @click="refresh">重试</el-button>
    </template>
    <template v-else-if="rounds.length">
      <span>预计 {{ switching }} 轮切换新版，{{ rounds.length - switching }} 轮沿用原版。</span>
      <span v-if="rounds.some(r => r.startedCount > 0)">已有人员填写的轮次不受本次修改影响，新版从下一轮使用。</span>
      <el-button link type="primary" @click="open('preview')">查看各轮影响</el-button>
    </template>
    <span v-else>暂无执行中或收尾中的轮次。</span>
  </div>
  <el-dialog
    v-model="visible"
    class="gs-designer-theme"
    :title="title"
    width="min(760px, 96vw)"
    append-to-body
    :show-close="!publishing"
    :close-on-click-modal="false"
    :close-on-press-escape="!publishing"
  >
    <template v-if="mode === 'confirm'">
      <el-form label-position="top">
        <el-form-item label="版本名称（选填）">
          <el-input v-model="versionName" maxlength="64" show-word-limit placeholder="留空时只显示系统版本号，如 v2" :disabled="publishing" />
        </el-form-item>
      </el-form>
      <p>发布将生成新版本。系统会在发布时重新核对各轮进度。</p>
    </template>
    <p v-if="mode !== 'result' && loading">正在核对关联轮次…</p>
    <p v-else-if="mode !== 'result' && failed">
      无法核对轮次，请重试。
      <el-button link type="primary" @click="refresh">重新核对</el-button>
    </p>
    <template v-else-if="displayRounds.length">
      <p>执行中且无人开始填写的轮次会切换新版。已有人员填写或提交的轮次整轮保留原版，新版从下一轮使用。收尾中的轮次沿用原版。</p>
      <ul class="rounds">
        <li v-for="round in displayRounds" :key="round.roundId">
          <div>
            <strong>{{ round.roundName }}</strong> · {{ round.status === 'closing' ? '收尾中' : '执行中' }} · v{{ round.versionNo }}
            <div>已开始 {{ round.startedCount }} 人，其中已提交 {{ round.submittedCount }} 人</div>
          </div>
          <el-tag :type="canSwitch(round) ? 'success' : 'info'">
            {{ canSwitch(round) ? (mode === 'result' ? '已切换至 v' + publishedNo : '将切换新版') : '沿用 v' + round.versionNo }}
          </el-tag>
        </li>
      </ul>
    </template>
    <p v-else>暂无执行中或收尾中的轮次。</p>
    <el-alert v-if="mode === 'confirm' && dirty" title="草稿有新修改，请取消后重新发布。" type="warning" :closable="false" />
    <template #footer>
      <el-button :disabled="publishing" @click="visible = false">{{ mode === 'confirm' ? '取消' : '知道了' }}</el-button>
      <el-button v-if="mode === 'confirm'" type="primary" :disabled="loading || failed || dirty" :loading="publishing" @click="publish">确认发布</el-button>
    </template>
  </el-dialog>
</template>

<script setup name="GsPublishImpact" lang="ts">
import { getPublishImpact, publishQuestionnaire } from '@/api/gs/questionnaire';
import type { PublishRound } from '@/api/gs/questionnaire/types';

const props = defineProps<{ questionnaireId: string | number; latestVersionNo: number; dirty: boolean }>();
const emit = defineEmits<{ published: [versionNo: number]; error: [error: unknown] }>();
const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const mode = ref<'preview' | 'confirm' | 'result'>('preview');
const visible = ref(false);
const loading = ref(false);
const failed = ref(false);
const publishing = ref(false);
const rounds = ref<PublishRound[]>([]);
const resultRounds = ref<PublishRound[]>([]);
const publishedNo = ref(0);
const versionName = ref('');
const canSwitch = (round: PublishRound) => round.status === 'running' && round.startedCount === 0 && round.submittedCount === 0;
const switching = computed(() => rounds.value.filter(canSwitch).length);
const displayRounds = computed(() => mode.value === 'result' ? resultRounds.value : rounds.value);
const title = computed(() => {
  if (mode.value === 'preview') return '发布新版对各轮的影响';
  if (mode.value === 'confirm') return '发布问卷';
  return '已发布 v' + publishedNo.value + (versionName.value.trim() ? ' · ' + versionName.value.trim() : '');
});

let requestId = 0;
const refresh = async () => {
  const seq = ++requestId;
  loading.value = true;
  failed.value = false;
  try {
    const { data } = await getPublishImpact(props.questionnaireId);
    if (seq === requestId) rounds.value = data.rounds;
  } catch {
    if (seq === requestId) failed.value = true;
  } finally {
    if (seq === requestId) loading.value = false;
  }
};
const open = (view: 'confirm' | 'preview') => {
  mode.value = view;
  versionName.value = '';
  visible.value = true;
  refresh();
};
const publish = async () => {
  if (publishing.value || props.dirty || loading.value || failed.value) return;
  publishing.value = true;
  try {
    const { data } = await publishQuestionnaire(props.questionnaireId, versionName.value.trim() || undefined);
    publishedNo.value = data.versionNo;
    versionName.value = data.versionName ?? versionName.value;
    resultRounds.value = data.rounds;
    mode.value = 'result';
    emit('published', data.versionNo);
    if (!data.rounds.length) {
      visible.value = false;
      proxy?.$modal.msgSuccess(title.value);
    }
    refresh();
  } catch (error) {
    emit('error', error);
    refresh();
  } finally {
    publishing.value = false;
  }
};
onMounted(() => {
  if (props.latestVersionNo > 0) refresh();
});
defineExpose({ confirm: () => open('confirm'), publishing, visible });
</script>

<style scoped>
.impact-summary { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-1) var(--space-2); color: var(--el-text-color-regular); font-size: var(--fs-meta); }
.rounds { padding: 0; list-style: none; max-height: 40vh; overflow: auto; }
.rounds li { padding: var(--space-2) 0; display: flex; justify-content: space-between; gap: var(--space-2); align-items: center; border-top: 1px solid var(--el-border-color-lighter); overflow-wrap: anywhere; }
.rounds li .el-tag { flex-shrink: 0; }
</style>
