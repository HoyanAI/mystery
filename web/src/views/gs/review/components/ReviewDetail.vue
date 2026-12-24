<template>
  <div v-loading="loading" class="review-detail" :class="{ 'draft-detail': draft }">
    <template v-if="detail">
      <div class="head">
        <el-descriptions :column="4" border size="small">
          <el-descriptions-item label="门店">{{ detail.task.storeCode }} {{ detail.task.storeName }}</el-descriptions-item>
          <el-descriptions-item label="承接人">{{ detail.task.visitorName || '-' }}</el-descriptions-item>
          <el-descriptions-item v-if="!draft" label="访问员提交次数">{{ detail.task.submitCount }}</el-descriptions-item>
          <el-descriptions-item v-if="!draft" label="当前总分">
            <b class="total">{{ scoreText(detail.total) }}</b>
            <span v-if="detail.missing.length" class="muted">（缺 {{ detail.missing.length }} 题判定）</span>
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.task.returnReason && !pendingReturn?.visitorCorrection" label="退回访问员的原因" :span="4">
            <span class="return-reason">{{ detail.task.returnReason }}</span>
          </el-descriptions-item>
        </el-descriptions>
        <el-alert v-if="!draft && pendingReturn" class="mt-2" type="warning" show-icon :closable="false">
          <template #title>
            <span class="return-reason">{{ pendingReturn.visitorCorrection ? '补正待复核 · 原退回原因' : '退回原因' }}：{{ pendingReturn.reason }}</span>
          </template>
        </el-alert>
        <details v-if="!draft && previousReturns.length" class="return-history mt-2">
          <summary>{{ pendingReturn ? '此前的内部退回记录' : '内部退回记录' }}（{{ previousReturns.length }} 次）</summary>
          <div v-for="(row, index) in previousReturns" :key="index" class="return-entry">
            <div class="return-reason">{{ row.reason }}</div>
          </div>
        </details>
        <el-button v-if="!draft" v-hasPermi="['gs:review:query']" class="mt-2" @click="historyOpen = true">访问员提交历史</el-button>
        <el-steps v-if="!draft" :active="activeStep" finish-status="success" align-center class="steps">
          <el-step v-for="s in steps" :key="s.key" :title="s.name" :description="s.state === 'current' ? '当前' : ''" />
        </el-steps>
        <div v-if="!draft" class="module-scores">
          <el-tag v-for="m in detail.modules" :key="m.moduleKey" :type="m.skipped ? 'info' : 'primary'" effect="plain">
            {{ m.title }}：{{ m.skipped ? '已跳过' : scoreText(m.score) }}
          </el-tag>
        </div>
      </div>

      <div v-if="groups.length || !draft" class="cols header-row">
        <div>题目</div>
        <div>访问员作答</div>
        <template v-if="!draft">
          <div>AI 判定</div>
          <div>CK 判定</div>
          <div>最终值与得分</div>
        </template>
      </div>
      <el-collapse v-if="groups.length || !draft" v-model="openModules">
        <el-collapse-item v-for="g in groups" :key="g.module.moduleKey" :name="g.module.moduleKey">
          <template #title>
            <b>{{ g.module.title }}</b>
            <el-tag v-if="g.module.skipped" size="small" type="info" class="ml-2">已跳过</el-tag>
            <span v-else-if="!draft" class="muted ml-2">得分 {{ scoreText(g.module.score) }}</span>
          </template>
          <div
            v-for="q in g.questions"
            :key="q.questionKey"
            class="cols qrow"
            :class="{ skipped: q.skipped, missing: !draft && q.needsJudge && !q.skipped && !isJudged(q) }"
          >
            <div class="qtitle">
              <div>{{ q.title }}</div>
              <div v-if="!draft" class="tags">
                <el-tag size="small" type="info">{{ Number(q.score) > 0 ? '分值 ' + q.score : '不计分' }}</el-tag>
                <el-tag v-if="Number(q.score) > 0" size="small" effect="plain">{{ SOURCE_TEXT[q.scoreSource] || q.scoreSource }}</el-tag>
                <el-tag v-if="q.hiddenFromVisitor" size="small" type="warning">访问员不可见</el-tag>
                <el-tag v-if="q.changedByVisitor" size="small" type="danger">补正中修改过</el-tag>
                <el-tag v-if="q.skipped" size="small" type="info">已跳过</el-tag>
              </div>
            </div>

            <div>
              <div>{{ answerText(q, q.visitor?.value) }}</div>
              <div v-for="a in q.attachments || []" :key="a.attachmentId" class="att">
                <el-button v-if="a.cleared" size="small" disabled>已清理（超过保存期限）</el-button>
                <span v-else-if="!a.previewUrl" class="muted">{{ a.fileName }}（暂无法预览）</span>
                <template v-else-if="urls[String(a.attachmentId)]">
                  <el-image
                    v-if="mediaKind(a.contentType) === 'image'"
                    :src="urls[String(a.attachmentId)]"
                    :preview-src-list="imageList(q)"
                    :initial-index="imageList(q).indexOf(urls[String(a.attachmentId)])"
                    fit="cover"
                    preview-teleported
                    class="thumb"
                    @error="onAttError"
                  />
                  <audio v-else-if="mediaKind(a.contentType) === 'audio'" :src="urls[String(a.attachmentId)]" controls preload="none" @error="onAttError" />
                  <video v-else-if="mediaKind(a.contentType) === 'video'" :src="urls[String(a.attachmentId)]" controls preload="none" class="video" @error="onAttError" />
                  <a v-else :href="urls[String(a.attachmentId)]" :download="a.fileName">{{ a.fileName }}</a>
                </template>
                <span v-else class="muted">{{ a.fileName }}（加载中）</span>
              </div>
              <el-collapse v-if="!draft && hasDictations(q)" class="dict">
                <el-collapse-item :name="q.questionKey">
                  <template #title><span class="muted">口述 {{ q.dictations?.length }} 条</span></template>
                  <div v-for="d in q.dictations" :key="String(d.dictationId)" class="dict-item">
                    <div class="muted">
                      <el-tag size="small" :type="dictationStatus(d.status).type" class="mr-1">{{ dictationStatus(d.status).label }}</el-tag>
                      {{ d.createTime ? proxy?.parseTime(d.createTime) : '' }} · {{ formatDuration(d.durationSec) }}
                    </div>
                    <template v-if="dictationDone(d.status)">
                      <div class="dict-label">转写原文</div>
                      <div class="dict-text" :class="{ clamp: !dictOpen[String(d.dictationId)] }">{{ d.transcript || '—' }}</div>
                      <div class="dict-label">整理结果</div>
                      <div class="dict-text" :class="{ clamp: !dictOpen[String(d.dictationId)] }">{{ d.organized || '—' }}</div>
                      <el-button
                        v-if="longText(d)"
                        link
                        type="primary"
                        size="small"
                        @click="dictOpen[String(d.dictationId)] = !dictOpen[String(d.dictationId)]"
                      >
                        {{ dictOpen[String(d.dictationId)] ? '收起' : '展开全文' }}
                      </el-button>
                      <div v-if="d.audioUrl">
                        <audio v-if="dictUrls[String(d.dictationId)]" :src="dictUrls[String(d.dictationId)]" controls autoplay preload="none" @error="onDictError(d)" />
                        <el-button v-else link type="primary" size="small" :loading="dictLoading[String(d.dictationId)]" @click="playDict(d)">播放录音</el-button>
                      </div>
                    </template>
                    <div v-else-if="d.status === 'cleared'" class="muted">已清理（超过保存期限）</div>
                    <div v-else-if="d.status === 'transcribing'" class="muted">转写中</div>
                    <div v-else class="muted">转写失败，访问员已改为手工填写或重试</div>
                  </div>
                </el-collapse-item>
              </el-collapse>
            </div>

            <div v-if="!draft">
              <template v-if="q.ai">
                <el-tag size="small" :type="AI_TAG[q.ai.status]?.type">{{ AI_TAG[q.ai.status]?.label || q.ai.status }}</el-tag>
                <span v-if="q.ai.status === 'ok'" class="ml-2">{{ scoreText(q.ai.judged) }}</span>
                <div v-if="q.ai.comment" class="muted">{{ q.ai.comment }}</div>
              </template>
              <span v-else class="muted">—</span>
            </div>

            <div v-if="!draft && q.scoreSource !== 'visitor' && !q.needsJudge" class="muted">无需判分</div>
            <div v-else-if="!draft && edits[q.questionKey]">
              <template v-if="detail.task.ckReadOnly">
                <div v-if="q.scoreSource === 'visitor'">{{ answerText(q, edits[q.questionKey].value) }}</div>
                <div v-else>{{ scoreText(q.ck?.judged) }} / {{ q.score }}</div>
                <div v-if="q.ck?.comment" class="muted">{{ q.ck.comment }}</div>
              </template>
              <template v-else-if="q.scoreSource === 'visitor'">
                <template v-if="canEdit(q) && !valueEditing[q.questionKey] && !edits[q.questionKey].valueDirty && !q.ck?.value">
                  <el-button link type="primary" @click="valueEditing[q.questionKey] = true">修改答案</el-button>
                </template>
                <template v-else>
                  <el-select
                    v-if="q.kind === 'single' || q.kind === 'multi'"
                    v-model="edits[q.questionKey].value"
                    :multiple="q.kind === 'multi'"
                    :disabled="!canEdit(q)"
                    size="small"
                    style="width: 100%"
                    @change="edits[q.questionKey].valueDirty = true"
                  >
                    <el-option v-for="o in q.options || []" :key="String(o.value)" :label="o.label" :value="o.value" />
                  </el-select>
                  <el-input-number
                    v-else-if="q.kind === 'rating'"
                    v-model="edits[q.questionKey].value as number"
                    :min="0"
                    :max="q.maxRating || 10"
                    :precision="0"
                    :disabled="!canEdit(q)"
                    size="small"
                    @change="edits[q.questionKey].valueDirty = true"
                  />
                  <el-input
                    v-else
                    v-model="edits[q.questionKey].value as string"
                    :disabled="!canEdit(q)"
                    size="small"
                    @input="edits[q.questionKey].valueDirty = true"
                  />
                </template>
              </template>
              <template v-else>
                <el-input-number
                  v-model="edits[q.questionKey].judged"
                  :min="0"
                  :max="Number(q.score)"
                  :precision="2"
                  :controls="false"
                  :disabled="!canEdit(q)"
                  size="small"
                  placeholder="得分"
                  style="width: 110px"
                />
                <span class="muted ml-2">/ {{ q.score }}</span>
                <div v-if="judgedError(q)" class="err">{{ judgedError(q) }}</div>
              </template>
              <el-input
                v-if="!detail.task.ckReadOnly"
                v-model="edits[q.questionKey].comment"
                :disabled="!canEdit(q)"
                size="small"
                maxlength="200"
                placeholder="说明"
                class="mt-1"
              />
              <div v-if="q.ck?.operatorName" class="muted">{{ q.ck.operatorName }} {{ q.ck.time ? proxy?.parseTime(q.ck.time) : '' }}</div>
            </div>

            <div v-if="!draft">
              <template v-if="q.final">
                <div>{{ answerText(q, q.final.value) }}</div>
                <el-tag v-if="q.final.layer" size="small" effect="plain">{{ LAYER_TEXT[q.final.layer] || q.final.layer }}</el-tag>
              </template>
              <div>得分 <b>{{ scoreText(q.earned) }}</b></div>
            </div>
          </div>
        </el-collapse-item>
      </el-collapse>

      <div v-if="!draft && detail.task.ckReadOnly" class="footer">
        <span class="muted">{{ detail.isQcStep ? '当前答卷待 QC 处理，当前账号仅可查看。' : '仅首次通过这份答卷的 CK 可继续审核，当前账号仅可查看。' }}</span>
      </div>
      <div v-else-if="!draft && !actionable" class="footer"><span class="muted">任务当前状态为「{{ statusText }}」，不在审核步骤中，仅可查看</span></div>
      <div v-else-if="actionable" class="footer">
        <span v-if="detail.missing.length" class="err">还有 {{ detail.missing.length }} 题缺判定</span>
        <span v-if="dirtyCount" class="muted">有 {{ dirtyCount }} 题未保存</span>
        <el-button v-if="!detail.isQcStep" v-hasPermi="['gs:review:judge']" type="primary" plain :loading="acting" :disabled="!dirtyCount" @click="handleSave">保存判定</el-button>
        <el-button v-hasPermi="['gs:review:return']" type="warning" :disabled="acting" @click="openReturn">退回</el-button>
        <el-tooltip v-if="!detail.isQcStep" :disabled="!passBlock" :content="passBlock" placement="top">
          <span>
            <el-button v-hasPermi="['gs:review:pass']" type="success" :loading="acting" :disabled="!!passBlock" @click="handlePass">通过（{{ nextName }}）</el-button>
          </span>
        </el-tooltip>
        <el-tooltip v-else :disabled="!releaseBlock" :content="releaseBlock" placement="top">
          <span>
            <el-button v-hasPermi="['gs:review:release']" type="success" :loading="acting" :disabled="!!releaseBlock" @click="handleRelease">放行</el-button>
          </span>
        </el-tooltip>
      </div>
    </template>
    <el-empty v-if="draft && !loading && !groups.length" :description="loadFailed ? '草稿加载失败' : '暂无已保存的草稿'" />

    <el-dialog v-if="!draft" v-model="historyOpen" title="访问员提交历史" width="min(860px, 94vw)" append-to-body destroy-on-close>
      <ReviewSubmissionHistory v-if="historyOpen" :task-id="taskId" />
    </el-dialog>

    <el-dialog v-if="actionable" v-model="returnDialog.visible" title="退回" width="min(580px, 94vw)" append-to-body>
      <el-form ref="returnFormRef" :model="returnDialog" :rules="returnRules" label-width="94px">
        <el-form-item label="退回到" prop="target">
          <el-select v-model="returnDialog.target" placeholder="请选择去向" style="width: 100%">
            <el-option v-for="t in detail?.returnTargets || []" :key="t.key" :label="t.key === 'visitor' ? '访问员（补正）' : t.name" :value="t.key" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="returnDialog.target === 'visitor'" label="补正题目" prop="questionKeys">
          <el-select v-model="returnDialog.questionKeys" multiple filterable placeholder="按模块或题目搜索，可多选" style="width: 100%">
            <el-option v-for="q in returnOptions" :key="q.key" :label="q.label" :value="q.key" />
          </el-select>
          <div class="muted">仅列出访问员本次可见的题目。所选题目需重新审核，若跳转改变，系统会自动安排补答。</div>
        </el-form-item>
        <el-form-item label="原因" prop="reason">
          <el-input v-model="returnDialog.reason" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="请写明需要复核的题目、具体问题和修改要求" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="returnDialog.submitting" @click="submitReturn">确 定</el-button>
        <el-button @click="returnDialog.visible = false">取 消</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { fetchAttachmentBlob, getReviewDraft, getReviewTask, passReview, releaseReview, returnReview, saveJudgements } from '@/api/gs/review';
import type { ReviewDetail, ReviewDictation, ReviewQuestion } from '@/api/gs/review/types';
import ReviewSubmissionHistory from './ReviewSubmissionHistory.vue';
import { ask } from '../../common/confirm';
import { reasonRule } from '../../visitor/status';
import { TASK_STATUS, statusMeta } from '../../task/status';
import {
  QuestionEdit,
  answerText,
  changedItems,
  editable,
  firstEditError,
  dictationDone,
  dictationStatus,
  formatDuration,
  groupByModule,
  hasDictations,
  initEdit,
  isDirty,
  mediaKind,
  needsAuthFetch,
  nextStepName,
  scoreText,
  stepStates,
  validateJudged
} from '../review';

const props = defineProps<{ taskId: number | string; draft?: boolean }>();
const emit = defineEmits<{ (e: 'done'): void; (e: 'loaded', d: ReviewDetail): void }>();

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const SOURCE_TEXT: Record<string, string> = { visitor: '访问员计分', ai: 'AI 计分', ck: 'CK 计分' };
const AI_TAG: Record<string, { label: string; type: 'success' | 'danger' | 'info' }> = {
  ok: { label: '成功', type: 'success' },
  failed: { label: '失败，转 CK', type: 'danger' },
  pending: { label: '判定中', type: 'info' }
};
const LAYER_TEXT: Record<string, string> = { visitor: '访问员', ai: 'AI', ck: 'CK', appeal: '申诉调整' };

const loading = ref(false);
const loadFailed = ref(false);
const historyOpen = ref(false);
const acting = ref(false);
const detail = ref<ReviewDetail>();
const edits = reactive<Record<string, QuestionEdit>>({});
const valueEditing = reactive<Record<string, boolean>>({});
const openModules = ref<string[]>([]);
const urls = reactive<Record<string, string>>({});
const dictUrls = reactive<Record<string, string>>({});
const dictLoading = reactive<Record<string, boolean>>({});
const dictOpen = reactive<Record<string, boolean>>({});
let dictBlobs: string[] = [];
let blobUrls: string[] = [];
let loadSeq = 0;

const pendingReturn = computed(() => detail.value?.task.ckReadOnly ? undefined : detail.value?.task.pendingReturn);
// 内部退回历史按时间倒序，访问员补正原因已记录在访问员提交历史中。
const previousReturns = computed(() => {
  const internalReturn = pendingReturn.value && !pendingReturn.value.visitorCorrection;
  return detail.value?.returnHistory?.slice(internalReturn ? 1 : 0) ?? [];
});
const steps = computed(() => stepStates(detail.value?.steps ?? [], detail.value?.currentStep));
const activeStep = computed(() => {
  const i = steps.value.findIndex((s) => s.state === 'current');
  return i < 0 ? 0 : i;
});
const groups = computed(() => {
  const questions = detail.value?.questions ?? [];
  const modules = detail.value?.modules ?? [];
  if (!props.draft) return groupByModule(modules, questions);
  const saved = questions.filter((q) => q.visitor?.value != null || q.attachments?.length);
  return groupByModule(modules, saved).filter((g) => g.questions.length);
});
const nextName = computed(() => nextStepName(detail.value?.steps ?? [], detail.value?.currentStep));
const dirtyCount = computed(() => (detail.value?.questions ?? []).filter((q) => editable(q, !!detail.value?.isQcStep) && isDirty(q, edits[q.questionKey])).length);
const passBlock = computed(() => {
  if (!detail.value) return '';
  if (dirtyCount.value) return '有未保存的改动，请先保存判定';
  if (detail.value.missing.length) return `还有 ${detail.value.missing.length} 题缺判定`;
  return '';
});
const releaseBlock = computed(() => (detail.value?.missing.length ? `还有 ${detail.value.missing.length} 题缺判定` : ''));

const actionable = computed(() => !props.draft && !!detail.value?.currentStep && !detail.value.task.ckReadOnly);
const canEdit = (q: ReviewQuestion) => actionable.value && editable(q, !!detail.value?.isQcStep);
const statusText = computed(() => statusMeta(TASK_STATUS, detail.value?.task.status ?? '').label);
const isJudged = (q: ReviewQuestion) => !detail.value?.missing.includes(q.questionKey);
const judgedError = (q: ReviewQuestion) => validateJudged(edits[q.questionKey]?.judged, q.score);
const imageList = (q: ReviewQuestion) =>
  (q.attachments ?? []).filter((a) => mediaKind(a.contentType) === 'image').map((a) => urls[String(a.attachmentId)]).filter(Boolean);

const longText = (d: ReviewDictation) => (d.transcript?.length ?? 0) > 80 || (d.organized?.length ?? 0) > 80;

const revokeDict = () => {
  dictBlobs.forEach((u) => URL.revokeObjectURL(u));
  dictBlobs = [];
  for (const m of [dictUrls, dictLoading, dictOpen]) Object.keys(m).forEach((k) => delete (m as Record<string, unknown>)[k]);
};

// 点击播放时才取音频：本地地址带令牌取 blob，绝对地址直接用
const playDict = async (d: ReviewDictation, url = d.audioUrl) => {
  if (!url) return;
  const id = String(d.dictationId);
  if (!needsAuthFetch(url)) {
    dictUrls[id] = url;
    return;
  }
  const seq = loadSeq;
  dictLoading[id] = true;
  try {
    const blob = await fetchAttachmentBlob(url);
    const u = URL.createObjectURL(blob);
    if (seq !== loadSeq) {
      URL.revokeObjectURL(u);
      return;
    }
    dictBlobs.push(u);
    dictUrls[id] = u;
  } catch {
    /* 静默 */
  } finally {
    if (seq === loadSeq) dictLoading[id] = false;
  }
};

// 录音地址加载失败：重新拉详情刷新地址，只重试一次
let dictRetried = false;
const onDictError = async (d: ReviewDictation) => {
  if (dictRetried) return;
  dictRetried = true;
  const seq = loadSeq;
  try {
    const res = await getReviewTask(props.taskId);
    if (seq !== loadSeq) return;
    const fresh = res.data.questions.flatMap((q) => q.dictations ?? []).find((x) => String(x.dictationId) === String(d.dictationId));
    if (fresh?.audioUrl && !needsAuthFetch(fresh.audioUrl)) dictUrls[String(d.dictationId)] = fresh.audioUrl;
  } catch {
    /* 静默 */
  }
};

const revokeAll = () => {
  revokeDict();
  blobUrls.forEach((u) => URL.revokeObjectURL(u));
  blobUrls = [];
  Object.keys(urls).forEach((k) => delete urls[k]);
};

const loadAttachments = (d: ReviewDetail, seq: number) => {
  for (const q of d.questions) {
    for (const a of q.attachments ?? []) {
      const id = String(a.attachmentId);
      if (a.cleared || !a.previewUrl) continue;
      if (!needsAuthFetch(a.previewUrl)) {
        urls[id] = a.previewUrl;
        continue;
      }
      fetchAttachmentBlob(a.previewUrl)
        .then((blob) => {
          const u = URL.createObjectURL(blob);
          if (seq !== loadSeq) {
            URL.revokeObjectURL(u);
            return;
          }
          blobUrls.push(u);
          urls[id] = u;
        })
        .catch(() => undefined);
    }
  }
};

// S3 预签名地址加载失败：重新拉一次详情刷新地址，只重试一次
let retried = false;
const onAttError = async () => {
  if (retried) return;
  retried = true;
  const seq = loadSeq;
  try {
    const res = await fetchDetail();
    if (seq !== loadSeq) return;
    for (const q of res.data?.questions ?? [])
      for (const a of q.attachments ?? []) if (!a.cleared && a.previewUrl && !needsAuthFetch(a.previewUrl)) urls[String(a.attachmentId)] = a.previewUrl;
  } catch {
    /* 静默 */
  }
};

const applyDetail = (d: ReviewDetail, reloadAttachments: boolean) => {
  detail.value = d;
  Object.keys(edits).forEach((k) => delete edits[k]);
  Object.keys(valueEditing).forEach((k) => delete valueEditing[k]);
  if (!props.draft) for (const q of d.questions) edits[q.questionKey] = initEdit(q);
  openModules.value = d.modules.filter((m) => props.draft || !m.skipped).map((m) => m.moduleKey);
  if (reloadAttachments) {
    revokeAll();
    loadAttachments(d, loadSeq);
  }
  emit('loaded', d);
};

const fetchDetail = () => (props.draft ? getReviewDraft(props.taskId) : getReviewTask(props.taskId));

const load = async () => {
  historyOpen.value = false;
  const seq = ++loadSeq;
  retried = false;
  dictRetried = false;
  loading.value = true;
  loadFailed.value = false;
  detail.value = undefined;
  revokeAll();
  try {
    const res = await fetchDetail();
    if (seq !== loadSeq) return;
    if (res.data) applyDetail(res.data, true);
  } catch (e) {
    if (!props.draft) throw e;
    if (seq === loadSeq) loadFailed.value = true;
  } finally {
    if (seq === loadSeq) loading.value = false;
  }
};

const handleSave = async () => {
  if (!detail.value || !actionable.value) return;
  const err = firstEditError(detail.value.questions, edits, detail.value.isQcStep);
  if (err) {
    proxy?.$modal.msgError(err);
    return;
  }
  const items = changedItems(detail.value.questions, edits, detail.value.isQcStep);
  if (!items.length) return;
  acting.value = true;
  try {
    const res = await saveJudgements(props.taskId, detail.value.currentStep as string, items);
    // 返回最新详情；附件地址不变，不重新取
    applyDetail(res.data, false);
    proxy?.$modal.msgSuccess('已保存');
  } finally {
    acting.value = false;
  }
};

const finishReviewAction = () => {
  window.dispatchEvent(new Event('gs:refresh-review-returns'));
  emit('done');
};

const handlePass = async () => {
  if (!detail.value || !actionable.value) return;
  if (!(await ask(proxy?.$modal.confirm(`确认通过，进入「${nextName.value}」？`)))) return;
  acting.value = true;
  try {
    await passReview(props.taskId, detail.value.currentStep as string);
    proxy?.$modal.msgSuccess('已通过');
    finishReviewAction();
  } finally {
    acting.value = false;
  }
};

const handleRelease = async () => {
  if (!detail.value || !actionable.value) return;
  if (!(await ask(proxy?.$modal.confirm('放行后将生成报告版本与结算条目，不可撤销，确认放行？')))) return;
  acting.value = true;
  try {
    await releaseReview(props.taskId, detail.value.currentStep as string);
    proxy?.$modal.msgSuccess('已放行');
    finishReviewAction();
  } finally {
    acting.value = false;
  }
};

// ---- 退回
const returnFormRef = ref<ElFormInstance>();
const returnDialog = reactive({ visible: false, submitting: false, target: '', reason: '', questionKeys: [] as string[] });
const returnOptions = computed(() =>
  groups.value.flatMap(({ module, questions }) =>
    questions.flatMap((q, i) => q.visitorVisible ? [{ key: q.questionKey, label: `${module.title} · 第 ${i + 1} 题 · ${q.title}` }] : [])
  )
);
const returnRules = {
  target: [{ required: true, message: '请选择退回去向', trigger: 'change' }],
  questionKeys: [{ type: 'array' as const, required: true, min: 1, message: '请至少选择一道补正题目', trigger: 'change' }],
  reason: [reasonRule('请输入退回原因')]
};
const openReturn = () => {
  if (!actionable.value) return;
  returnDialog.target = '';
  returnDialog.reason = '';
  returnDialog.questionKeys = [];
  returnDialog.visible = true;
  returnFormRef.value?.clearValidate();
};
const submitReturn = () => {
  returnFormRef.value?.validate(async (valid: boolean) => {
    if (!valid || !detail.value || !actionable.value) return;
    returnDialog.submitting = true;
    try {
      const keys = returnDialog.target === 'visitor' ? returnDialog.questionKeys : undefined;
      await returnReview(props.taskId, detail.value.currentStep as string, returnDialog.target, returnDialog.reason.trim(), keys);
      proxy?.$modal.msgSuccess('已退回');
      returnDialog.visible = false;
      finishReviewAction();
    } finally {
      returnDialog.submitting = false;
    }
  });
};

watch(() => [props.taskId, props.draft], load, { immediate: true });
onBeforeUnmount(() => {
  loadSeq++;
  revokeAll();
});
</script>

<style scoped>
.review-detail { padding-bottom: 72px; }
.return-reason { white-space: pre-wrap; overflow-wrap: anywhere; color: var(--el-text-color-primary); font-size: 14px; line-height: 1.6; }
.return-history summary { cursor: pointer; color: var(--el-color-primary); font-size: 14px; }
.return-entry { padding: 8px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
.steps { margin: 16px 0 8px; }
.module-scores { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
.total { font-size: 18px; }
.muted { color: var(--el-text-color-secondary); font-size: 12px; }
.err { color: var(--el-color-danger); font-size: 12px; }
.cols { display: grid; grid-template-columns: 1.2fr 1.2fr 1fr 1.2fr 1fr; gap: 12px; align-items: start; }
.draft-detail .cols { grid-template-columns: 1fr 2fr; }
.header-row { padding: 8px 0; font-weight: 600; border-bottom: 1px solid var(--el-border-color); }
.qrow { padding: 10px 0; border-bottom: 1px dashed var(--el-border-color-lighter); }
.qrow.missing { background: var(--el-color-warning-light-9); }
.qrow.skipped { opacity: 0.5; }
.tags { display: flex; flex-wrap: wrap; gap: 4px; margin-top: 4px; }
.att { margin-top: 6px; }
.dict { margin-top: 6px; }
.dict-item { padding: 6px 0; border-bottom: 1px dashed var(--el-border-color-lighter); }
.dict-label { margin-top: 4px; font-size: 12px; color: var(--el-text-color-secondary); }
.dict-text { white-space: pre-wrap; word-break: break-all; }
.dict-text.clamp { display: -webkit-box; -webkit-line-clamp: 3; line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; }
.thumb { width: 96px; height: 72px; border-radius: 4px; }
.video { max-width: 220px; max-height: 160px; }
.footer {
  position: sticky;
  bottom: 0;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 12px;
  padding: 12px 0;
  background: var(--el-bg-color);
  border-top: 1px solid var(--el-border-color);
}
</style>
