<template>
  <div v-loading="loading" class="report-detail">
    <template v-if="detail">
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
      <el-descriptions :column="4" border size="small">
        <el-descriptions-item label="轮次">{{ detail.roundName }}</el-descriptions-item>
        <el-descriptions-item label="门店">{{ detail.storeCode }} {{ detail.storeName }}</el-descriptions-item>
        <el-descriptions-item label="大区 / 小区">{{ detail.region || '-' }} / {{ detail.subRegion || '-' }}</el-descriptions-item>
        <el-descriptions-item label="省 / 市">{{ detail.province || '-' }} / {{ detail.city || '-' }}</el-descriptions-item>
        <el-descriptions-item label="放行时间">{{ proxy?.parseTime(detail.releasedTime) }}</el-descriptions-item>
        <el-descriptions-item label="地址" :span="2">{{ detail.address || '-' }}</el-descriptions-item>
        <el-descriptions-item label="总分">
          <b class="total">{{ scoreText(detail.total) }}</b>
          <el-tag :type="passMeta(detail.passed).type" class="ml-2">{{ passMeta(detail.passed).label }}</el-tag>
          <span class="muted ml-2">合格线 {{ scoreText(detail.passLine) }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="报告版本">
          <el-select v-model="versionNo" size="small" style="width: 150px" @change="onVersionChange">
            <el-option v-for="v in detail.versions" :key="v.versionNo" :label="versionLabel(v)" :value="v.versionNo" />
          </el-select>
        </el-descriptions-item>
      </el-descriptions>

      <div class="modules">
        <div v-for="m in detail.modules" :key="m.moduleKey" class="module-bar">
          <span class="name">{{ m.title }}</span>
          <el-progress :percentage="m.skipped ? 0 : moduleBarPercent(m.score)" :show-text="false" :stroke-width="10" class="bar" />
          <span class="val">{{ m.skipped ? '已跳过' : scoreText(m.score) }}</span>
        </div>
      </div>

      <el-tabs v-model="tab">
        <el-tab-pane label="报告内容" name="content">
          <el-collapse v-model="openModules">
            <el-collapse-item v-for="g in detail.modules" :key="g.moduleKey" :name="g.moduleKey">
              <template #title>
                <b>{{ g.title }}</b>
                <el-tag v-if="g.skipped" size="small" type="info" class="ml-2">已跳过</el-tag>
                <span v-else class="muted ml-2">得分 {{ scoreText(g.score) }}</span>
              </template>
              <el-empty v-if="!g.questions?.length" description="没有题目" :image-size="40" />
              <div v-for="q in g.questions" :key="q.questionKey" class="q" :class="{ skipped: q.skipped }">
                <div class="q-head">
                  <span class="q-title">{{ q.title }}</span>
                  <el-tag v-if="q.hiddenFromClient" size="small" type="warning" class="ml-2">客户不可见</el-tag>
                  <el-tag v-if="q.skipped" size="small" type="info" class="ml-2">已跳过</el-tag>
                  <span class="q-score">{{ questionScoreText(q.score, q.maxScore) }}</span>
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
import { fetchReportBlob, getReportAttachmentUrl, getReportDetail, getReportFileUrl } from '@/api/gs/report';
import type { ReportAttachment, ReportDetail, ReportVersion } from '@/api/gs/report/types';
import { checkPermi } from '@/utils/permission';
import { submitAppeal } from '@/api/gs/appeal';
import { APPEAL_MAX_LEN, statusMeta, validateContent } from '../../appeal/appeal';
import ReportFiles from './ReportFiles.vue';
import { fileKind, mediaKindOf, moduleBarPercent, needsAuthFetch, passMeta, questionScoreText, scoreText } from '../report';

const props = defineProps<{ taskId: number | string; staff: boolean }>();
const emit = defineEmits<{ (e: 'loaded', d: ReportDetail): void }>();

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const router = useRouter();
const loading = ref(false);
const appealDlg = reactive({ visible: false, content: '', loading: false });
const detail = ref<ReportDetail>();
const versionNo = ref<number>();
const tab = ref('content');
const openModules = ref<string[]>([]);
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
const goAppeal = () => {
  const id = detail.value?.appeal?.openAppealId;
  if (id) router.push({ path: '/gs-portal/appeal', query: { appealId: String(id) } });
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
.total { font-size: 20px; }
.appeal-bar { margin-bottom: 12px; }
.muted { color: var(--el-text-color-secondary); font-size: 12px; }
.ml-2 { margin-left: 8px; }
.modules { margin: 12px 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 6px 24px; }
.module-bar { display: flex; align-items: center; gap: 8px; }
.module-bar .name { width: 120px; flex: none; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.module-bar .bar { flex: 1; }
.module-bar .val { width: 56px; text-align: right; flex: none; }
.q { padding: 8px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
.q.skipped { opacity: 0.5; }
.q-head { display: flex; align-items: center; }
.q-title { font-weight: 500; }
.q-score { margin-left: auto; color: var(--el-text-color-secondary); }
.q-answer { margin-top: 4px; white-space: pre-wrap; word-break: break-all; }
.atts { margin-top: 6px; display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
.att { display: flex; align-items: center; gap: 6px; }
.thumb { width: 96px; height: 96px; border-radius: 4px; }
.video { max-width: 320px; }
.err { color: var(--el-color-danger); font-size: 12px; }
.pdf { width: 100%; height: 78vh; border: 0; }
</style>
