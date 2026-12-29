<template>
  <div ref="container" v-loading="loading" class="review-detail" :class="{ 'draft-detail': draft }">
    <template v-if="detail">
      <div class="head">
        <div v-if="!draft" class="detail-heading">
          <el-button v-if="source" link type="primary" icon="ArrowLeft" @click="emit('close')">返回{{ source }}</el-button>
          <b>{{ detail.task.storeName }}</b>
          <el-tag :type="statusMeta(TASK_STATUS, detail.task.status).type">{{ statusText }}</el-tag>
          <el-button v-hasPermi="['gs:review:query']" class="history-link" link type="primary" @click="openHistory()">访问员提交历史</el-button>
        </div>
        <el-descriptions :column="compact ? 2 : draft ? 4 : 6" :border="!!draft" size="small">
          <el-descriptions-item label="门店"
            >{{ detail.task.storeCode }}<span v-if="draft"> {{ detail.task.storeName }}</span></el-descriptions-item
          >
          <el-descriptions-item v-if="!draft" label="轮次">{{ detail.task.roundName }}</el-descriptions-item>
          <el-descriptions-item v-if="!draft" label="审核步骤">{{ detail.task.currentStepName }}</el-descriptions-item>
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
            <span class="return-reason">{{ pendingReturn.visitorCorrection ? '待重评 · 原退回原因' : '退回原因' }}：{{ pendingReturn.reason }}</span>
          </template>
        </el-alert>
        <details v-if="!draft && previousReturns.length" class="return-history mt-2">
          <summary>{{ pendingReturn ? '此前的内部退回记录' : '内部退回记录' }}（{{ previousReturns.length }} 次）</summary>
          <div v-for="(row, index) in previousReturns" :key="index" class="return-entry">
            <div class="return-reason">{{ row.reason }}</div>
          </div>
        </details>
        <div v-if="!draft && steps.length" class="steps" aria-label="审核进度">
          <span v-for="s in steps" :key="s.key" :aria-current="s.state === 'current' ? 'step' : undefined">
            {{ s.name }}{{ s.state === 'current' ? '（当前）' : '' }}
          </span>
        </div>
      </div>

      <div class="review-workspace" :class="{ 'outline-closed': !outlineOpen }">
        <aside v-if="!draft" class="review-outline">
          <div class="outline-title">
            <b>问卷大纲</b>
            <el-button link @click="outlineOpen = !outlineOpen">{{ outlineOpen ? '收起' : '展开' }}</el-button>
          </div>
          <template v-if="outlineOpen">
            <el-input v-model="keyword" clearable placeholder="搜索题目" size="small" />
            <div class="outline-filters">
              <button
                v-for="option in questionFilters"
                :key="option.key"
                type="button"
                class="outline-filter"
                :class="{ active: questionFilter === option.key }"
                :aria-pressed="questionFilter === option.key"
                @click="questionFilter = option.key"
              >
                <span>{{ option.label }}</span
                ><b>{{ option.count }}</b>
              </button>
            </div>
            <div class="outline-scroll">
              <el-empty v-if="!outlineGroups.length" description="暂无匹配题目" :image-size="48" />
              <div v-for="g in outlineGroups" :key="g.module.moduleKey" class="outline-module">
                <div class="outline-module-title">
                  <b>{{ g.module.title }}</b
                  ><span class="muted">{{ g.module.skipped ? '已跳过' : scoreText(g.module.score) }}</span>
                </div>
                <button
                  v-for="q in g.questions"
                  :key="q.questionKey"
                  type="button"
                  class="outline-question"
                  :class="{ active: selectedQuestion === q.questionKey }"
                  @click="locateQuestion(q)"
                >
                  <span>{{ questionNumbers[q.questionKey] }}. {{ q.title }}</span>
                  <small v-if="q.changedByVisitor" class="marker">补正</small>
                  <small v-else-if="!isJudged(q)" class="marker">待判定</small>
                  <small v-else-if="q.ai?.status === 'failed'" class="marker">AI 失败</small>
                </button>
              </div>
            </div>
          </template>
        </aside>
        <div ref="questionScroll" class="question-scroll">
          <div v-if="groups.length || !draft" class="cols header-row">
            <div>{{ draft ? '题目' : '题目、作答与证据' }}</div>
            <div>{{ draft ? '访问员作答' : '判定与结果' }}</div>
          </div>
          <el-collapse v-if="groups.length || !draft" v-model="openModules">
            <el-collapse-item v-for="g in groups" :key="g.module.moduleKey" :name="g.module.moduleKey">
              <template #title>
                <b>{{ g.module.title }}</b>
                <el-tag v-if="g.module.skipped" size="small" type="info" class="ml-2">已跳过</el-tag>
                <span v-else-if="!draft && g.module.score != null" class="muted ml-2">得分 {{ scoreText(g.module.score) }}</span>
              </template>
              <div
                v-for="q in g.questions"
                :key="q.questionKey"
                :id="questionElementId(q.questionKey)"
                class="cols qrow"
                :class="{
                  skipped: q.skipped,
                  missing: !draft && q.needsJudge && !q.skipped && !isJudged(q),
                  selected: selectedQuestion === q.questionKey
                }"
              >
                <div class="evidence">
                  <div class="qtitle">
                    <div class="question-title">
                      <span class="question-number">{{ questionNumbers[q.questionKey] }}</span> {{ q.title }}
                    </div>
                    <div v-if="!draft" class="tags">
                      <el-tag size="small" type="info">{{ Number(q.score) > 0 ? q.score + ' 分' : '不计分' }}</el-tag>
                      <el-tag
                        v-if="Number(q.score) > 0 && (q.earned == null || q.final?.layer !== q.scoreSource)"
                        size="small"
                        type="info"
                        effect="plain"
                        >{{ SOURCE_TEXT[q.scoreSource] || q.scoreSource }}</el-tag
                      >
                      <el-tag v-if="q.hiddenFromVisitor" size="small" type="info">访问员不可见</el-tag>
                      <el-tag v-if="q.changedByVisitor" size="small" type="warning">补正中修改过</el-tag>
                      <el-tag v-if="q.skipped" size="small" type="info">已跳过</el-tag>
                    </div>
                  </div>

                  <div class="visitor-answer">
                    <div class="answer-line">
                      <span class="muted">访问员作答</span>
                      <span>{{ answerText(q, q.visitor?.value) }}</span>
                    </div>
                    <el-button
                      v-if="!draft && q.changedByVisitor"
                      v-hasPermi="['gs:review:query']"
                      link
                      type="primary"
                      size="small"
                      @click="openHistory(q.questionKey)"
                      >查看此前提交</el-button
                    >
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
                        <audio
                          v-else-if="mediaKind(a.contentType) === 'audio'"
                          :src="urls[String(a.attachmentId)]"
                          controls
                          preload="none"
                          @error="onAttError"
                        />
                        <video
                          v-else-if="mediaKind(a.contentType) === 'video'"
                          :src="urls[String(a.attachmentId)]"
                          controls
                          preload="none"
                          class="video"
                          @error="onAttError"
                        />
                        <a v-else :href="urls[String(a.attachmentId)]" :download="a.fileName">{{ a.fileName }}</a>
                      </template>
                      <span v-else class="muted">{{ a.fileName }}（加载中）</span>
                    </div>
                    <el-collapse v-if="!draft && hasDictations(q)" class="dict">
                      <el-collapse-item :name="q.questionKey">
                        <template #title
                          ><span class="muted">口述 {{ q.dictations?.length }} 条</span></template
                        >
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
                              <audio
                                v-if="dictUrls[String(d.dictationId)]"
                                :src="dictUrls[String(d.dictationId)]"
                                controls
                                autoplay
                                preload="none"
                                @error="onDictError(d)"
                              />
                              <el-button v-else link type="primary" size="small" :loading="dictLoading[String(d.dictationId)]" @click="playDict(d)"
                                >播放录音</el-button
                              >
                            </div>
                          </template>
                          <div v-else-if="d.status === 'cleared'" class="muted">已清理（超过保存期限）</div>
                          <div v-else-if="d.status === 'transcribing'" class="muted">转写中</div>
                          <div v-else class="muted">转写失败，访问员已改为手工填写或重试</div>
                        </div>
                      </el-collapse-item>
                    </el-collapse>
                  </div>
                </div>
                <div v-if="!draft && hasJudgement(q)" class="judgement">
                  <div v-if="q.ai">
                    <div class="result-line">
                      <span>AI 判定</span>
                      <b v-if="usesAiScore(q)">{{ q.earned }} / {{ q.score }} 分</b>
                      <template v-else>
                        <el-tag size="small" :type="AI_TAG[q.ai.status]?.type ?? 'info'">{{ AI_TAG[q.ai.status]?.label || q.ai.status }}</el-tag>
                        <span v-if="q.ai.status === 'ok'">{{ scoreText(q.ai.judged) }} 分</span>
                      </template>
                    </div>
                    <div v-if="q.ai.comment" class="muted">{{ q.ai.comment }}</div>
                  </div>
                  <div v-if="showFinalAnswer(q) || (q.earned != null && !usesAiScore(q))" class="final-result result-line">
                    <span v-if="showFinalAnswer(q)">最终答案　{{ answerText(q, q.final?.value) }}</span>
                    <b v-if="q.earned != null && !usesAiScore(q)">{{ q.earned }} / {{ q.score }} 分</b>
                    <span v-if="q.final?.layer" class="muted">{{ resultSource(q) }}</span>
                  </div>
                  <template v-if="canEdit(q) && edits[q.questionKey]">
                    <div class="result-line">
                      <template v-if="q.scoreSource === 'visitor'">
                        <template v-if="!valueEditing[q.questionKey] && q.ck?.value == null">
                          <el-button link type="primary" @click="valueEditing[q.questionKey] = true">修改答案</el-button>
                        </template>
                        <template v-else>
                          <el-select
                            v-if="q.kind === 'single' || q.kind === 'multi'"
                            v-model="edits[q.questionKey].value"
                            :multiple="q.kind === 'multi'"
                            size="small"
                            aria-label="修改答案"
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
                            aria-label="修改答案"
                            size="small"
                            @change="edits[q.questionKey].valueDirty = true"
                          />
                          <el-input
                            v-else
                            v-model="edits[q.questionKey].value as string"
                            aria-label="修改答案"
                            size="small"
                            @input="edits[q.questionKey].valueDirty = true"
                          />
                        </template>
                      </template>
                      <template v-else>
                        <span>CK 评分</span>
                        <el-input-number
                          v-model="edits[q.questionKey].judged"
                          :min="0"
                          :max="Number(q.score)"
                          :precision="2"
                          :controls="false"
                          aria-label="CK 评分"
                          size="small"
                          placeholder="得分"
                          class="judge-score"
                        />
                        <span class="muted">/ {{ q.score }}</span>
                      </template>
                      <el-button
                        v-if="!commentEditing[q.questionKey] && !q.ck?.comment"
                        link
                        type="primary"
                        @click="commentEditing[q.questionKey] = true"
                      >
                        添加说明
                      </el-button>
                    </div>
                    <div v-if="judgedError(q)" class="err">{{ judgedError(q) }}</div>
                    <el-input
                      v-if="commentEditing[q.questionKey] || q.ck?.comment"
                      v-model="edits[q.questionKey].comment"
                      :autofocus="commentEditing[q.questionKey]"
                      size="small"
                      maxlength="200"
                      placeholder="说明"
                    />
                  </template>
                  <template v-else>
                    <div v-if="q.ck?.value != null && q.final?.layer !== 'ck'">CK 答案　{{ answerText(q, q.ck.value) }}</div>
                    <div v-if="q.ck?.judged != null && (q.final?.layer !== 'ck' || q.earned == null)">CK 评分　{{ q.ck.judged }} / {{ q.score }}</div>
                    <div v-if="!isJudged(q)" class="muted">待判定</div>
                    <div v-if="q.ck?.comment">说明　{{ q.ck.comment }}</div>
                  </template>
                  <div v-if="q.ck?.operatorName" class="muted">{{ q.ck.operatorName }} {{ q.ck.time ? proxy?.parseTime(q.ck.time) : '' }}</div>
                </div>
              </div>
            </el-collapse-item>
          </el-collapse>
        </div>
      </div>

      <div v-if="!draft && detail.task.ckReadOnly" class="footer">
        <span class="muted">{{ detail.isQcStep ? '当前答卷待 QC 处理，当前账号仅可查看。' : '当前账号没有评分权限，仅可查看。' }}</span>
      </div>
      <div v-else-if="!draft && !actionable" class="footer">
        <span class="muted">任务当前状态为「{{ statusText }}」，不在审核步骤中，仅可查看</span>
      </div>
      <div v-else-if="actionable" class="footer">
        <el-button v-if="detail.missing.length" class="footer-count" link type="danger" @click="locateMissing"
          >还有 {{ detail.missing.length }} 题缺判定</el-button
        >
        <span v-else class="muted footer-count">待判定 0 题</span>
        <span class="muted">未保存 {{ dirtyCount }} 题</span>
        <el-button
          v-if="!detail.isQcStep"
          v-hasPermi="['gs:review:judge']"
          type="primary"
          plain
          :loading="acting"
          :disabled="!dirtyCount"
          @click="handleSave"
          >保存判定</el-button
        >
        <el-button v-hasPermi="['gs:review:return']" type="warning" :disabled="acting" @click="openReturn">退回</el-button>
        <el-tooltip v-if="!detail.isQcStep" :disabled="!passBlock" :content="passBlock" placement="top">
          <span>
            <el-button v-hasPermi="['gs:review:pass']" type="success" :loading="acting" :disabled="!!passBlock" @click="handlePass"
              >通过（{{ nextName }}）</el-button
            >
          </span>
        </el-tooltip>
        <el-tooltip v-else :disabled="!releaseBlock" :content="releaseBlock" placement="top">
          <span>
            <el-button v-hasPermi="['gs:review:release']" type="success" :loading="acting" :disabled="!!releaseBlock" @click="handleRelease"
              >放行</el-button
            >
          </span>
        </el-tooltip>
      </div>
    </template>
    <el-empty v-if="draft && !loading && !groups.length" :description="loadFailed ? '草稿加载失败' : '暂无已保存的草稿'" />

    <el-dialog v-if="!draft" v-model="historyOpen" title="访问员提交历史" width="min(860px, 94vw)" append-to-body destroy-on-close>
      <ReviewSubmissionHistory v-if="historyOpen" :task-id="taskId" :focus-question-key="historyQuestion" />
    </el-dialog>

    <el-dialog v-if="actionable" v-model="returnDialog.visible" title="退回" width="min(580px, 94vw)" append-to-body>
      <el-form ref="returnFormRef" :model="returnDialog" :rules="returnRules" label-width="94px">
        <el-form-item label="退回到" prop="target">
          <el-select v-model="returnDialog.target" placeholder="请选择去向" style="width: 100%">
            <el-option
              v-for="t in detail?.returnTargets || []"
              :key="t.key"
              :label="t.key === 'visitor' ? '访问员（补正）' : t.name"
              :value="t.key"
            />
          </el-select>
        </el-form-item>
        <el-form-item v-if="returnDialog.target === 'visitor'" label="补正题目" prop="questionKeys">
          <el-select v-model="returnDialog.questionKeys" multiple filterable placeholder="按模块或题目搜索，可多选" style="width: 100%">
            <el-option v-for="q in returnOptions" :key="q.key" :label="q.label" :value="q.key" />
          </el-select>
          <div class="muted">仅列出访问员本次可见的题目。所选题目需重新审核，若跳转改变，系统会自动安排补答。</div>
        </el-form-item>
        <el-form-item label="原因" prop="reason">
          <el-input
            v-model="returnDialog.reason"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="请写明需要复核的题目、具体问题和修改要求"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="returnDialog.visible = false">取 消</el-button>
        <el-button type="primary" :loading="returnDialog.submitting" @click="submitReturn">确 定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { nextTick } from 'vue';
import { useResizeObserver } from '@vueuse/core';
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

const props = defineProps<{ taskId: number | string; draft?: boolean; source?: string }>();
const emit = defineEmits<{ (e: 'done'): void; (e: 'close'): void; (e: 'loaded', d: ReviewDetail): void }>();

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const SOURCE_TEXT: Record<string, string> = { visitor: '访问员计分', ai: 'AI 计分', ck: 'CK 计分' };
const AI_TAG: Record<string, { label: string; type: 'success' | 'danger' | 'primary' }> = {
  ok: { label: '成功', type: 'success' },
  failed: { label: '失败，转 CK', type: 'danger' },
  pending: { label: '判定中', type: 'primary' }
};

const loading = ref(false);
const loadFailed = ref(false);
const historyOpen = ref(false);
const historyQuestion = ref<string>();
const openHistory = (key?: string) => {
  historyQuestion.value = key;
  historyOpen.value = true;
};
const container = ref<HTMLElement>();
const compact = ref(window.innerWidth <= 900);
const outlineOpen = ref(!compact.value);
useResizeObserver(container, ([entry]) => {
  const width = entry?.contentRect.width;
  if (!width || compact.value === width <= 900) return;
  compact.value = width <= 900;
  outlineOpen.value = !compact.value;
});
const keyword = ref('');
type QuestionFilter = 'all' | 'missing' | 'changed' | 'failed';
const questionFilter = ref<QuestionFilter>('all');
const selectedQuestion = ref('');
const questionScroll = ref<HTMLElement>();
const questionElementId = (key: string) => 'review-' + encodeURIComponent(key);

const acting = ref(false);
const detail = ref<ReviewDetail>();
const edits = reactive<Record<string, QuestionEdit>>({});
const valueEditing = reactive<Record<string, boolean>>({});
const commentEditing = reactive<Record<string, boolean>>({});
const openModules = ref<string[]>([]);
const urls = reactive<Record<string, string>>({});
const dictUrls = reactive<Record<string, string>>({});
const dictLoading = reactive<Record<string, boolean>>({});
const dictOpen = reactive<Record<string, boolean>>({});
let dictBlobs: string[] = [];
let blobUrls: string[] = [];
let loadSeq = 0;

const pendingReturn = computed(() => (detail.value?.task.ckReadOnly ? undefined : detail.value?.task.pendingReturn));
// 内部退回历史按时间倒序，访问员补正原因已记录在访问员提交历史中。
const previousReturns = computed(() => {
  const internalReturn = pendingReturn.value && !pendingReturn.value.visitorCorrection;
  return detail.value?.returnHistory?.slice(internalReturn ? 1 : 0) ?? [];
});
const steps = computed(() => stepStates(detail.value?.steps ?? [], detail.value?.currentStep));
const groups = computed(() => {
  const questions = detail.value?.questions ?? [];
  const modules = detail.value?.modules ?? [];
  if (!props.draft) return groupByModule(modules, questions);
  const saved = questions.filter((q) => q.visitor?.value != null || q.attachments?.length);
  return groupByModule(modules, saved).filter((g) => g.questions.length);
});
const questionNumbers = computed(() => Object.fromEntries(groups.value.flatMap((g) => g.questions).map((q, index) => [q.questionKey, index + 1])));
const questionFilters = computed<{ key: QuestionFilter; label: string; count: number }[]>(() => {
  const questions = detail.value?.questions ?? [];
  return [
    { key: 'all', label: '全部题目', count: questions.length },
    { key: 'missing', label: '待判定', count: detail.value?.missing.length ?? 0 },
    { key: 'changed', label: '补正修改', count: questions.filter((q) => q.changedByVisitor).length },
    { key: 'failed', label: 'AI 失败', count: questions.filter((q) => q.ai?.status === 'failed').length }
  ];
});
const outlineGroups = computed(() =>
  groups.value
    .map((g) => ({
      ...g,
      questions: g.questions.filter((q) => {
        const key = keyword.value.trim().toLowerCase();
        if (key && !(q.title ?? '').toLowerCase().includes(key) && !String(questionNumbers.value[q.questionKey]).includes(key)) return false;
        if (questionFilter.value === 'missing') return !isJudged(q);
        if (questionFilter.value === 'changed') return q.changedByVisitor;
        if (questionFilter.value === 'failed') return q.ai?.status === 'failed';
        return true;
      })
    }))
    .filter((g) => g.questions.length)
);
const locateQuestion = async (q: ReviewQuestion) => {
  if (compact.value) outlineOpen.value = false;
  selectedQuestion.value = q.questionKey;
  const module = groups.value.find((g) => g.questions.some((item) => item.questionKey === q.questionKey));
  if (module && !openModules.value.includes(module.module.moduleKey)) openModules.value.push(module.module.moduleKey);
  await nextTick();
  const row = Array.from(questionScroll.value?.querySelectorAll('.qrow') ?? []).find((item) => item.id === questionElementId(q.questionKey));
  row?.scrollIntoView?.({ block: 'start', behavior: 'smooth' });
};
const locateMissing = () => {
  questionFilter.value = 'missing';
  keyword.value = '';
  const q = detail.value?.questions.find((item) => !isJudged(item));
  if (q) locateQuestion(q);
};
const nextName = computed(() => nextStepName(detail.value?.steps ?? [], detail.value?.currentStep));
const dirtyCount = computed(
  () => (detail.value?.questions ?? []).filter((q) => editable(q, !!detail.value?.isQcStep) && isDirty(q, edits[q.questionKey])).length
);
const passBlock = computed(() => {
  if (!detail.value) return '';
  if (dirtyCount.value) return '有未保存的改动，请先保存判定';
  if (detail.value.missing.length) return `还有 ${detail.value.missing.length} 题缺判定`;
  return '';
});
const releaseBlock = computed(() => (detail.value?.missing.length ? `还有 ${detail.value.missing.length} 题缺判定` : ''));

const actionable = computed(() => !props.draft && !!detail.value?.currentStep && !detail.value.task.ckReadOnly);
const canEdit = (q: ReviewQuestion) => actionable.value && editable(q, !!detail.value?.isQcStep);
const showFinalAnswer = (q: ReviewQuestion) =>
  q.final?.value != null &&
  (q.final.layer === 'appeal' ||
    (q.final.layer === 'ck' && q.scoreSource === 'visitor') ||
    answerText(q, q.final.value) !== answerText(q, q.visitor?.value));
const usesAiScore = (q: ReviewQuestion) => q.ai?.status === 'ok' && q.final?.layer === 'ai' && q.earned != null;
const resultSource = (q: ReviewQuestion) => {
  const layer = q.final?.layer;
  if (!layer) return '';
  if (layer === 'ck' && q.scoreSource === 'visitor') return 'CK 改答';
  return layer === 'appeal' ? '申诉调整' : SOURCE_TEXT[layer] || layer;
};
const hasJudgement = (q: ReviewQuestion) =>
  canEdit(q) ||
  q.ai ||
  q.earned != null ||
  showFinalAnswer(q) ||
  !isJudged(q) ||
  q.ck?.judged != null ||
  q.ck?.value != null ||
  q.ck?.comment ||
  q.ck?.operatorName;
const statusText = computed(() => statusMeta(TASK_STATUS, detail.value?.task.status ?? '').label);
const isJudged = (q: ReviewQuestion) => !detail.value?.missing.includes(q.questionKey);
const judgedError = (q: ReviewQuestion) => validateJudged(edits[q.questionKey]?.judged, q.score);
const imageList = (q: ReviewQuestion) =>
  (q.attachments ?? [])
    .filter((a) => mediaKind(a.contentType) === 'image')
    .map((a) => urls[String(a.attachmentId)])
    .filter(Boolean);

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
      for (const a of q.attachments ?? [])
        if (!a.cleared && a.previewUrl && !needsAuthFetch(a.previewUrl)) urls[String(a.attachmentId)] = a.previewUrl;
  } catch {
    /* 静默 */
  }
};

const applyDetail = (d: ReviewDetail, reloadAttachments: boolean) => {
  detail.value = d;
  Object.keys(edits).forEach((k) => delete edits[k]);
  Object.keys(valueEditing).forEach((k) => delete valueEditing[k]);
  Object.keys(commentEditing).forEach((k) => delete commentEditing[k]);
  if (!props.draft) for (const q of d.questions) edits[q.questionKey] = initEdit(q);
  openModules.value = groupByModule(d.modules, d.questions)
    .filter((g) => props.draft || !g.module.skipped)
    .map((g) => g.module.moduleKey);
  if (reloadAttachments) {
    revokeAll();
    loadAttachments(d, loadSeq);
  }
  emit('loaded', d);
};

const fetchDetail = () => (props.draft ? getReviewDraft(props.taskId) : getReviewTask(props.taskId));

const load = async () => {
  historyOpen.value = false;
  keyword.value = '';
  questionFilter.value = 'all';
  selectedQuestion.value = '';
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

const handlePass = async () => {
  if (!detail.value || !actionable.value) return;
  if (!(await ask(proxy?.$modal.confirm(`确认通过，进入「${nextName.value}」？`)))) return;
  acting.value = true;
  try {
    await passReview(props.taskId, detail.value.currentStep as string);
    proxy?.$modal.msgSuccess('已通过');
    emit('done');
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
    emit('done');
  } finally {
    acting.value = false;
  }
};

// ---- 退回
const returnFormRef = ref<ElFormInstance>();
const returnDialog = reactive({ visible: false, submitting: false, target: '', reason: '', questionKeys: [] as string[] });
const returnOptions = computed(() =>
  groups.value.flatMap(({ module, questions }) =>
    questions.flatMap((q, i) => (q.visitorVisible ? [{ key: q.questionKey, label: `${module.title} · 第 ${i + 1} 题 · ${q.title}` }] : []))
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
      emit('done');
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

<style>
/* 内容加载完成后，由详情标题行提供返回操作。加载失败时仍保留抽屉的关闭按钮。 */
.review-drawer:has(.detail-heading) > .el-drawer__header {
  display: none;
}
.review-drawer .el-drawer__body {
  min-height: 0;
  padding: var(--space-3) var(--space-4);
}
</style>
<style scoped>
.review-detail {
  container-type: inline-size;
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}
.head {
  flex: none;
  max-height: 40vh;
  overflow-y: auto;
  margin-bottom: var(--space-2);
}
.detail-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
  margin-bottom: var(--space-2);
}
.detail-heading b {
  font-size: var(--fs-page-title);
}
.history-link {
  margin-left: auto;
}
.review-workspace {
  display: grid;
  grid-template-columns: minmax(210px, 17%) minmax(0, 1fr);
  gap: var(--space-3);
  flex: 1;
  min-height: 0;
}
.review-workspace.outline-closed {
  grid-template-columns: auto minmax(0, 1fr);
}
.draft-detail .review-workspace {
  display: block;
}
.review-outline {
  min-height: 0;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  border: 1px solid var(--el-border-color);
  border-radius: var(--radius-sm);
  padding: var(--space-3);
}
.outline-title,
.outline-module-title {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-1);
}
.outline-scroll {
  overflow-y: auto;
  min-height: 0;
}
.outline-module {
  margin-bottom: var(--space-3);
}
.outline-module-title {
  margin: var(--space-2) 0;
}
.outline-question {
  display: flex;
  width: 100%;
  gap: var(--space-1);
  justify-content: space-between;
  align-items: start;
  text-align: left;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--el-text-color-regular);
  padding: var(--space-2);
  cursor: pointer;
}
.outline-question span {
  min-width: 0;
  overflow-wrap: anywhere;
}
.outline-filter {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  border: none;
  background: transparent;
  color: var(--el-text-color-regular);
  padding: var(--space-2);
  border-radius: var(--radius-sm);
  cursor: pointer;
}
.outline-filter.active,
.outline-filter:hover,
.outline-question.active,
.outline-question:hover {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.marker {
  white-space: nowrap;
  color: var(--el-color-warning);
}
.question-scroll {
  min-height: 0;
  overflow-y: auto;
}
.evidence,
.judgement {
  min-width: 0;
  overflow-wrap: anywhere;
}
.evidence {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}
.evidence:only-child {
  grid-column: 1 / -1;
}
.draft-detail .evidence {
  display: grid;
  grid-template-columns: 1fr 2fr;
  gap: var(--space-3);
}
.draft-detail .qrow {
  display: block;
}
.judgement {
  padding-left: var(--space-3);
  border-left: 1px solid var(--el-border-color-lighter);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.qtitle,
.answer-line,
.result-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1) var(--space-2);
}
.answer-line {
  align-items: baseline;
}
.result-line > .el-button + .el-button {
  margin-left: 0;
}
.result-line .judge-score {
  width: calc(var(--space-8) * 2);
}
.result-line b {
  font-size: var(--el-font-size-base);
  color: var(--el-text-color-primary);
}
.result-line > * {
  max-width: 100%;
}
.visitor-answer audio,
.visitor-answer video {
  max-width: 100%;
}
.question-title {
  font-weight: 600;
}
.question-number {
  display: inline-block;
  border-radius: var(--radius-sm);
  padding: 0 var(--space-2);
  margin-right: var(--space-1);
  background: var(--surface-container-low);
}
.qrow.selected {
  box-shadow: inset 3px 0 var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.qrow.selected .question-number {
  background: var(--el-color-primary);
  color: var(--color-on-primary);
}
.qrow {
  scroll-margin-top: var(--space-8);
}

.return-reason {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  color: var(--el-text-color-primary);
  font-size: var(--el-font-size-base);
  line-height: 1.6;
}
.return-history summary {
  cursor: pointer;
  color: var(--el-color-primary);
  font-size: var(--el-font-size-base);
}
.return-entry {
  padding: var(--space-2) 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.steps {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-top: var(--space-2);
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-small);
}
.steps [aria-current] {
  color: var(--el-color-primary);
  font-weight: 600;
}
.steps span + span::before {
  content: '›';
  margin-right: var(--space-2);
}
.total {
  font-size: var(--fs-page-title);
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-extra-small);
}
.err {
  color: var(--el-color-danger);
  font-size: var(--el-font-size-extra-small);
}
.cols {
  display: grid;
  grid-template-columns: minmax(0, 64fr) minmax(0, 36fr);
  gap: var(--space-3);
  align-items: start;
}
.draft-detail .cols {
  grid-template-columns: 1fr 2fr;
}
.header-row {
  position: sticky;
  top: 0;
  z-index: 2;
  background: var(--el-bg-color);
  padding: var(--space-2) 0;
  font-weight: 600;
  border-bottom: 1px solid var(--el-border-color);
}
.qrow {
  padding: var(--space-3) var(--space-2);
  border-bottom: 1px dashed var(--el-border-color-lighter);
}
.qrow.missing {
  background: var(--el-color-warning-light-9);
}
.qrow.skipped {
  opacity: 0.5;
}
.tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-1);
}
.att {
  margin-top: var(--space-2);
}
.dict {
  margin-top: var(--space-2);
}
.dict-item {
  padding: var(--space-2) 0;
  border-bottom: 1px dashed var(--el-border-color-lighter);
}
.dict-label {
  margin-top: var(--space-1);
  font-size: var(--el-font-size-extra-small);
  color: var(--el-text-color-secondary);
}
.dict-text {
  white-space: pre-wrap;
  word-break: break-all;
}
.dict-text.clamp {
  display: -webkit-box;
  -webkit-line-clamp: 3;
  line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.thumb {
  width: 96px;
  height: 72px;
  border-radius: var(--radius-sm);
}
.video {
  max-width: 220px;
  max-height: 160px;
}
.footer-count {
  margin-right: auto;
}
.footer {
  flex: none;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-3) 0;
  background: var(--el-bg-color);
  border-top: 1px solid var(--el-border-color);
}
@container (max-width: 900px) {
  .review-workspace,
  .review-workspace.outline-closed {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: auto minmax(0, 1fr);
    row-gap: var(--space-1);
    position: relative;
  }
  .review-outline {
    padding: var(--space-1) var(--space-2);
  }
  .review-workspace:not(.outline-closed) .review-outline {
    position: absolute;
    inset: 0;
    z-index: 3;
    background: var(--el-bg-color);
  }
  .question-scroll {
    grid-row: 2;
  }
  .outline-scroll {
    flex: none;
  }
  .outline-filters {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .header-row {
    display: none;
  }
  .qrow,
  .draft-detail .qrow {
    grid-template-columns: minmax(0, 1fr);
  }
  .judgement {
    padding-left: 0;
    border-left: 0;
    border-top: 1px solid var(--el-border-color-lighter);
    padding-top: var(--space-2);
  }
  .judgement:has(> .final-result:first-child + .result-line:last-child) {
    flex-flow: row wrap;
    align-items: center;
    justify-content: space-between;
  }
  .footer {
    flex-wrap: wrap;
    gap: var(--space-2);
    padding: var(--space-2) 0 0;
  }
  .footer .el-button + .el-button {
    margin-left: 0;
  }
}
</style>
