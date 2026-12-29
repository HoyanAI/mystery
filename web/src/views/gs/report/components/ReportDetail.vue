<template>
  <div v-loading="loading" class="report-detail">
    <template v-if="detail">
      <header class="report-overview">
        <div class="report-identity">
          <div>
            <h2>{{ detail.storeName }}</h2>
            <div class="identity-meta"><span>{{ detail.storeCode }}</span><span>{{ detail.roundName }}</span></div>
          </div>
          <div class="version-field">
            <span class="muted">报告版本</span>
            <el-select v-model="versionNo" size="small" aria-label="报告版本" @change="onVersionChange">
              <el-option v-for="v in detail.versions" :key="v.versionNo" :label="versionLabel(v)" :value="v.versionNo" />
            </el-select>
          </div>
        </div>
        <div class="report-result">
          <span class="muted">总分</span>
          <b class="total">{{ scoreText(detail.total) }}</b>
          <el-tag :type="passMeta(detail.passed).type">{{ passMeta(detail.passed).label }}</el-tag>
          <span class="muted">合格线 {{ scoreText(detail.passLine) }}</span>
        </div>
      </header>
      <dl class="report-meta">
        <div><dt>大区 / 小区</dt><dd>{{ detail.region || '-' }} / {{ detail.subRegion || '-' }}</dd></div>
        <div><dt>省 / 市</dt><dd>{{ detail.province || '-' }} / {{ detail.city || '-' }}</dd></div>
        <div><dt>放行时间</dt><dd>{{ proxy?.parseTime(detail.releasedTime) }}</dd></div>
        <div><dt>地址</dt><dd>{{ detail.address || '-' }}</dd></div>
      </dl>
      <el-alert v-if="showAppeal" :type="appealAlertType" :closable="false" show-icon class="appeal-bar">
        <template #title>
          <span v-if="detail.appeal.openAppealId">
            该报告有未关闭的申诉：
            <el-tag :type="statusMeta(detail.appeal.openStatus).type" size="small">{{ statusMeta(detail.appeal.openStatus).label }}</el-tag>
            <el-button v-hasPermi="['gs:appeal:query']" link type="primary" @click="goAppeal">查看申诉</el-button>
          </span>
          <span v-else-if="detail.appeal.canAppeal">
            可发起申诉，申诉期截止 {{ proxy?.parseTime(detail.appeal.windowEnd) }}
            <el-button v-hasPermi="['gs:appeal:submit']" type="primary" size="small" class="ml-2" @click="openAppeal">发起申诉</el-button>
          </span>
          <span v-else>不能申诉：{{ detail.appeal.reason || '—' }}</span>
        </template>
      </el-alert>
      <el-tabs v-model="tab">
        <el-tab-pane label="报告内容" name="content">
          <div class="content-layout">
            <nav class="module-directory" aria-label="模块目录">
              <h3>模块目录</h3>
              <button v-for="m in detail.modules" :key="m.moduleKey" type="button" class="module-link" @click="goModule(m.moduleKey)">
                <span class="module-label"><span>{{ m.title }}</span><strong>{{ m.skipped ? '已跳过' : scoreText(m.score) }}</strong></span>
                <el-progress :percentage="m.skipped ? 0 : moduleBarPercent(m.score)" :show-text="false" />
              </button>
            </nav>
            <div ref="contentRef" class="report-content">
              <el-collapse v-model="openModules">
                <el-collapse-item v-for="g in detail.modules" :key="g.moduleKey" :name="g.moduleKey" :data-module="g.moduleKey">
                  <template #title>
                    <b>{{ g.title }}</b>
                    <el-tag v-if="g.skipped" size="small" type="info" class="ml-2">已跳过</el-tag>
                    <span v-else class="muted ml-2">得分 {{ scoreText(g.score) }}</span>
                  </template>
                  <el-empty v-if="!g.questions?.length" description="没有题目" :image-size="40" />
                  <div v-for="q in g.questions" :key="q.questionKey" class="q" :class="{ skipped: q.skipped }">
                    <div class="q-head">
                      <span class="q-title">{{ q.title }}</span>
                      <el-tag v-if="q.hiddenFromClient" size="small" type="info" class="ml-2">客户不可见</el-tag>
                      <el-tag v-if="q.skipped" size="small" type="info" class="ml-2">已跳过</el-tag>
                      <span class="q-score">得分 {{ questionScoreText(q.score, q.maxScore) }}</span>
                    </div>
                    <div v-if="q.answerText !== null && q.answerText !== undefined || q.skipped" class="q-answer">{{ q.skipped ? '—' : q.answerText || '未作答' }}</div>
                    <div v-if="q.attachments?.length" class="atts">
                      <div v-for="a in q.attachments" :key="a.attachmentId" class="att">
                        <template v-if="att[String(a.attachmentId)]?.url">
                          <el-image
                            v-if="kindOf(a) === 'image'"
                            :src="att[String(a.attachmentId)].url"
                            :preview-src-list="[att[String(a.attachmentId)].url]"
                            fit="cover"
                            class="thumb"
                            preview-teleported
                          />
                          <audio v-else-if="kindOf(a) === 'audio'" :src="att[String(a.attachmentId)].url" controls preload="none" />
                          <video v-else-if="kindOf(a) === 'video'" :src="att[String(a.attachmentId)].url" controls preload="none" class="video" />
                          <el-link v-else type="primary" :href="att[String(a.attachmentId)].url" :download="a.fileName" target="_blank">下载 {{ a.fileName }}</el-link>
                        </template>
                        <template v-else-if="a.cleared">
                          <el-button size="small" disabled>已清理（超过保存期限）</el-button>
                        </template>
                        <template v-else-if="a.allowed === false">
                          <el-button size="small" disabled>无权限查看{{ a.audio ? '录音' : '附件' }}</el-button>
                        </template>
                        <template v-else>
                          <el-button size="small" :loading="att[String(a.attachmentId)]?.loading" @click="loadAtt(a)">
                            {{ a.audio ? '播放录音' : '查看' }}：{{ a.fileName }}
                          </el-button>
                          <span v-if="att[String(a.attachmentId)]?.error" class="err">{{ att[String(a.attachmentId)].error }}</span>
                        </template>
                      </div>
                    </div>
                  </div>
                </el-collapse-item>
              </el-collapse>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="staff" :label="'上传的报告（' + detail.files.length + '）'" name="files">
          <el-empty v-if="!detail.files.length" description="暂无已发布的上传报告" :image-size="60" />
          <el-table v-else border :data="detail.files">
            <el-table-column label="标题" prop="title" show-overflow-tooltip />
            <el-table-column label="文件" prop="fileName" show-overflow-tooltip />
            <el-table-column label="版本" align="center" width="80">
              <template #default="scope">v{{ scope.row.versionNo }}</template>
            </el-table-column>
            <el-table-column label="发布时间" align="center" width="170">
              <template #default="scope">{{ proxy?.parseTime(scope.row.publishedTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" align="center" width="120">
              <template #default="scope">
                <el-button link type="primary" @click="openFile(scope.row.fileId, scope.row.versionNo, scope.row.contentType, scope.row.fileName)">
                  {{ scope.row.previewable ? '预览' : '下载' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="staff && canManageFiles" label="上传报告" name="manage" lazy>
          <ReportFiles :task-id="detail.taskId" @changed="reloadFiles" />
        </el-tab-pane>
      </el-tabs>
    </template>

    <el-dialog v-model="appealDlg.visible" title="发起申诉" width="520px" append-to-body destroy-on-close>
      <el-input v-model="appealDlg.content" type="textarea" :rows="6" :maxlength="APPEAL_MAX_LEN" show-word-limit placeholder="请说明申诉理由（必填）" />
      <template #footer>
        <el-button @click="appealDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="appealDlg.loading" @click="submitAppealForm">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="preview.visible" :title="preview.title" width="80%" top="4vh" append-to-body destroy-on-close>
      <iframe v-if="preview.url" :src="preview.url" class="pdf" />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { nextTick } from 'vue';
import { fetchReportBlob, getReportAttachmentUrl, getReportDetail, getReportFileUrl } from '@/api/gs/report';
import type { ReportAttachment, ReportDetail, ReportVersion } from '@/api/gs/report/types';
import { checkPermi } from '@/utils/permission';
import { submitAppeal } from '@/api/gs/appeal';
import { APPEAL_MAX_LEN, statusMeta, validateContent } from '../../appeal/appeal';
import ReportFiles from './ReportFiles.vue';
import { fileKind, mediaKindOf, moduleBarPercent, needsAuthFetch, passMeta, questionScoreText, scoreText } from '../report';

const props = defineProps<{ taskId: number | string; staff: boolean }>();
const emit = defineEmits<{ (e: 'loaded', d: ReportDetail): void; (e: 'open-appeal'): void }>();

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const router = useRouter();
const loading = ref(false);
const appealDlg = reactive({ visible: false, content: '', loading: false });
const detail = ref<ReportDetail>();
const versionNo = ref<number>();
const tab = ref('content');
const openModules = ref<string[]>([]);
const contentRef = ref<HTMLElement>();

const goModule = async (key: string) => {
  if (!openModules.value.includes(key)) openModules.value = [...openModules.value, key];
  await nextTick();
  const module = Array.from(contentRef.value?.querySelectorAll<HTMLElement>('[data-module]') ?? []).find((item) => item.dataset.module === key);
  module?.scrollIntoView({ block: 'start' });
};
const att = reactive<Record<string, { url?: string; loading?: boolean; error?: string }>>({});
const preview = reactive({ visible: false, title: '', url: '' });
let blobUrls: string[] = [];
let seq = 0;

const canManageFiles = computed(() => checkPermi(['gs:reportFile:list']));
const kindOf = (a: ReportAttachment) => mediaKindOf(a);
const versionLabel = (v: ReportVersion) => `v${v.versionNo}（${scoreText(v.total)} 分）`;

const revokeAll = () => {
  blobUrls.forEach((u) => URL.revokeObjectURL(u));
  blobUrls = [];
  Object.keys(att).forEach((k) => delete att[k]);
};

const load = async (v?: number) => {
  const my = ++seq;
  loading.value = true;
  revokeAll();
  try {
    const res = await getReportDetail(props.taskId, v);
    if (my !== seq) return;
    detail.value = res.data;
    versionNo.value = res.data.versionNo;
    openModules.value = res.data.modules.filter((m) => !m.skipped).map((m) => m.moduleKey);
    emit('loaded', res.data);
  } finally {
    if (my === seq) loading.value = false;
  }
};

// 员工没有发起权限：只在有未关闭申诉时显示
const showAppeal = computed(() => !!detail.value?.appeal && (!!detail.value.appeal.openAppealId || checkPermi(['gs:appeal:submit'])));
const appealAlertType = computed(() => (detail.value?.appeal?.canAppeal ? 'success' : detail.value?.appeal?.openAppealId ? 'warning' : 'info'));

const openAppeal = () => {
  appealDlg.content = '';
  appealDlg.visible = true;
};
const submitAppealForm = async () => {
  const err = validateContent(appealDlg.content);
  if (err) return proxy?.$modal.msgWarning(err);
  appealDlg.loading = true;
  try {
    await submitAppeal({ taskId: props.taskId, content: appealDlg.content.trim() });
    proxy?.$modal.msgSuccess('申诉已提交');
    appealDlg.visible = false;
    await load(versionNo.value);
  } finally {
    appealDlg.loading = false;
  }
};
const goAppeal = async () => {
  const id = detail.value?.appeal?.openAppealId;
  if (!id) return;
  const failure = await router.push({ path: '/gs-portal/appeal', query: { appealId: String(id) } });
  if (!failure) emit('open-appeal');
};

const onVersionChange = (v: number) => load(v);

// 只刷新已发布的上传报告，不重载整份详情
const reloadFiles = async () => {
  try {
    const res = await getReportDetail(props.taskId, versionNo.value);
    if (detail.value) detail.value.files = res.data.files;
  } catch {
    /* 静默 */
  }
};

// 解析地址：本地地址带令牌取 blob，绝对地址直接用
const resolveUrl = async (url: string, my: number): Promise<string> => {
  if (!needsAuthFetch(url)) return url;
  const blob = await fetchReportBlob(url);
  const u = URL.createObjectURL(blob);
  if (my !== seq) {
    URL.revokeObjectURL(u);
    throw new Error('stale');
  }
  blobUrls.push(u);
  return u;
};

const loadAtt = async (a: ReportAttachment) => {
  const id = String(a.attachmentId);
  const my = seq;
  att[id] = { loading: true };
  try {
    const res = await getReportAttachmentUrl(a.attachmentId);
    if (my !== seq) return;
    const url = await resolveUrl(res.data.url, my);
    if (my === seq) att[id] = { url };
  } catch (e: any) {
    if (my !== seq) return;
    att[id] = { error: e instanceof Error ? e.message : undefined };
  }
};

const openFile = async (fileId: number | string, ver: number | undefined, contentType?: string, fileName?: string) => {
  const my = seq;
  try {
    const res = await getReportFileUrl(fileId, ver);
    const { url, inline } = res.data;
    let real: string;
    try {
      real = await resolveUrl(url, my);
    } catch (e: any) {
      // 取文件的错误响应不经过拦截器，这里提示
      if (e?.message !== 'stale') proxy?.$modal.msgError(e?.message || '无法打开文件');
      return;
    }
    if (inline && fileKind(contentType, fileName) === 'pdf') {
      preview.title = fileName || '报告预览';
      preview.url = real;
      preview.visible = true;
    } else {
      const a = document.createElement('a');
      a.href = real;
      a.download = fileName || '';
      a.target = '_blank';
      a.click();
    }
  } catch (e: any) {
    // 取地址请求带 silentError，拦截器不提示，这里是唯一提示
    proxy?.$modal.msgError(e?.message || '无法打开文件');
  }
};

watch(() => props.taskId, () => load(), { immediate: true });
onBeforeUnmount(() => {
  seq++;
  revokeAll();
});
</script>

<style scoped>
.report-overview {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  border-bottom: 1px solid var(--el-border-color-lighter);
  padding: var(--space-3) 0;
}
.report-identity { display: flex; flex: 1 1 auto; align-items: center; flex-wrap: wrap; gap: var(--space-4); min-width: 0; }
.report-identity h2 { margin: 0; font-size: var(--fs-page-title); overflow-wrap: anywhere; }
.identity-meta { color: var(--text-secondary); display: flex; flex-wrap: wrap; gap: var(--space-2); }
.version-field { display: flex; flex-direction: column; gap: var(--space-1); min-width: min(12rem, 100%); }
.report-result { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-2); }
.total { font-size: var(--fs-page-title); color: var(--color-primary); }
.appeal-bar { margin-bottom: var(--space-3); }
.muted { color: var(--text-secondary); font-size: var(--fs-meta); }
.ml-2 { margin-left: var(--space-2); }
.report-meta { display: flex; flex-wrap: wrap; gap: var(--space-3) var(--space-5); margin: var(--space-3) 0; }
.report-meta div { min-width: 0; }
.report-meta dt { color: var(--text-secondary); font-size: var(--fs-meta); }
.report-meta dd { margin: 0; overflow-wrap: anywhere; }
.content-layout { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 3fr); gap: var(--space-4); align-items: start; }
.module-directory { display: grid; gap: var(--space-1); padding: var(--space-3); background: var(--surface-container-low); border-radius: var(--radius-sm); max-height: 58vh; overflow-y: auto; }
.module-directory h3 { margin: 0 0 var(--space-2); font-size: var(--fs-section); }
.module-link { display: grid; gap: var(--space-1); padding: var(--space-2); border: 0; border-radius: var(--radius-sm); background: transparent; font: inherit; color: var(--text-primary); cursor: pointer; text-align: left; }
.module-link:hover, .module-link:focus-visible { background: var(--color-primary-soft); }
.module-label { display: flex; justify-content: space-between; align-items: baseline; gap: var(--space-2); }
.module-label span { overflow-wrap: anywhere; }
.module-label strong { flex: none; }
.report-content { min-width: 0; max-height: 58vh; overflow-y: auto; }
.report-content :deep(.el-collapse-item__header) { min-height: var(--row-min-height); height: auto; line-height: var(--lh-body); padding-block: var(--space-2); }
.q { padding: var(--space-3) 0; border-bottom: 1px solid var(--el-border-color-lighter); }
.q:last-child { border-bottom: 0; }
.q.skipped { color: var(--text-secondary); }
.q-head { display: flex; flex-wrap: wrap; align-items: baseline; gap: var(--space-1) var(--space-2); }
.q-head .ml-2 { margin-left: 0; }
.q-title { flex: 1 1 60%; min-width: 0; font-weight: 600; overflow-wrap: anywhere; }
.q-score { margin-left: auto; font-weight: 600; color: var(--text-primary); }
.q-answer { margin-top: var(--space-2); padding: var(--space-2) var(--space-3); background: var(--surface-container-low); border-radius: var(--radius-sm); white-space: pre-wrap; overflow-wrap: anywhere; }
.atts { margin-top: var(--space-2); display: flex; flex-wrap: wrap; gap: var(--space-2); align-items: center; }
.att { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2); min-width: 0; max-width: 100%; }
.att :deep(.el-button) { height: auto; min-height: var(--control-height-sm); max-width: 100%; white-space: normal; overflow-wrap: anywhere; }
.att :deep(.el-button > span) { min-width: 0; }
.att audio, .att :deep(.el-link) { max-width: 100%; overflow-wrap: anywhere; }
.thumb { width: 96px; height: 96px; border-radius: var(--radius-sm); }
.video { max-width: min(100%, 320px); }
.err { color: var(--el-color-danger); font-size: var(--fs-meta); }
.pdf { width: 100%; height: 78vh; border: 0; }
@media (max-width: 767px) {
  .content-layout { grid-template-columns: minmax(0, 1fr); }
  .module-directory { max-height: none; grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); }
  .report-content { max-height: none; overflow: visible; }
  .module-directory h3 { grid-column: 1 / -1; }
}
</style>
