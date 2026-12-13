<template>
  <div class="app-container p-2">
    <PageHeader
      :title="'租户第三方登录配置'"
      :subtitle="tenantId ? `租户编号：${tenantId}` : '当前登录租户'"
    />

    <div class="header-actions">
      <el-button type="primary" icon="Promotion" @click="openSyncDialog">立即同步</el-button>
      <el-button icon="Document" @click="openLogsDrawer">同步日志</el-button>
      <el-button icon="Back" @click="goBack">返回列表</el-button>
    </div>

    <SurfaceCard tier="lowest" no-pad class="tabs-card">
      <el-tabs v-model="activeTab" class="sso-tabs">
        <el-tab-pane
          v-for="p in platforms"
          :key="p.code"
          :label="p.label"
          :name="p.code"
        >
          <div class="tab-body" v-loading="loading">
            <el-form
              :ref="(el) => setFormRef(p.code, el as ElFormInstance)"
              :model="forms[p.code]"
              label-width="160px"
              class="sso-form"
            >
              <el-form-item label="CorpId / 企业 ID">
                <el-input v-model="forms[p.code].corpId" placeholder="企业 ID" clearable />
              </el-form-item>
              <el-form-item label="AppId / AppKey">
                <el-input v-model="forms[p.code].appId" placeholder="应用 AppId" clearable />
              </el-form-item>
              <el-form-item label="AppSecret">
                <el-input
                  v-model="forms[p.code].appSecret"
                  type="password"
                  placeholder="留空则不更新现有值"
                  show-password
                  clearable
                />
                <div class="form-hint">出于安全考虑，已保存的 AppSecret 会脱敏显示；留空提交表示不修改。</div>
              </el-form-item>
              <el-form-item label="AgentId">
                <el-input v-model="forms[p.code].agentId" placeholder="自建应用 AgentId" clearable />
              </el-form-item>
              <el-form-item label="回调地址 (RedirectUri)">
                <el-input v-model="forms[p.code].redirectUri" placeholder="https://xxx/sso-callback" clearable />
              </el-form-item>

              <el-form-item label="同步通讯录">
                <el-switch v-model="forms[p.code].syncEnabled" />
              </el-form-item>
              <el-form-item label="允许登录">
                <el-switch v-model="forms[p.code].loginEnabled" />
              </el-form-item>
              <el-form-item label="部门架构权威源">
                <div class="dept-master">
                  <el-switch v-model="forms[p.code].isDeptMaster" />
                  <span class="form-hint">每个租户只能有一个部门架构权威源</span>
                </div>
              </el-form-item>

              <el-form-item>
                <el-button
                  type="primary"
                  :loading="savingMap[p.code]"
                  @click="handleSave(p.code)"
                >保存 {{ p.label }} 配置</el-button>
                <el-button
                  v-if="forms[p.code].id"
                  type="danger"
                  plain
                  @click="handleDelete(p.code)"
                >删除</el-button>
              </el-form-item>
            </el-form>
          </div>
        </el-tab-pane>
      </el-tabs>
    </SurfaceCard>

    <!-- 立即同步 Dialog -->
    <el-dialog v-model="syncDialog.visible" title="立即同步通讯录" width="420px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="平台">
          <el-select v-model="syncDialog.platform" placeholder="请选择平台" style="width: 100%">
            <el-option v-for="p in platforms" :key="p.code" :label="p.label" :value="p.code" />
          </el-select>
        </el-form-item>
        <el-alert
          v-if="syncDialog.result"
          :type="syncResultType"
          :title="syncDialog.result.status"
          :closable="false"
          show-icon
          style="margin-top: 8px"
        >
          <div class="sync-result">
            <div>总数：{{ syncDialog.result.totalCount ?? 0 }}</div>
            <div>新增：{{ syncDialog.result.createdCount ?? 0 }}</div>
            <div>更新：{{ syncDialog.result.updatedCount ?? 0 }}</div>
            <div>失败：{{ syncDialog.result.failedCount ?? 0 }}</div>
            <div v-if="syncDialog.result.errorMessage" class="err">{{ syncDialog.result.errorMessage }}</div>
          </div>
        </el-alert>
      </el-form>
      <template #footer>
        <el-button @click="syncDialog.visible = false">关闭</el-button>
        <el-button type="primary" :loading="syncDialog.running" @click="runSync">{{ syncDialog.running ? '同步中...' : '确认同步' }}</el-button>
      </template>
    </el-dialog>

    <!-- 同步日志 Drawer -->
    <el-drawer v-model="logsDrawer.visible" title="同步日志（最近 20 条）" size="520px">
      <div class="logs-toolbar">
        <el-select
          v-model="logsDrawer.platform"
          placeholder="全部平台"
          clearable
          style="width: 180px"
          @change="loadLogs"
        >
          <el-option v-for="p in platforms" :key="p.code" :label="p.label" :value="p.code" />
        </el-select>
        <el-button icon="Refresh" @click="loadLogs">刷新</el-button>
      </div>
      <el-empty v-if="!logsDrawer.loading && logsDrawer.rows.length === 0" description="暂无日志" />
      <el-timeline v-else>
        <el-timeline-item
          v-for="log in logsDrawer.rows"
          :key="log.id"
          :type="timelineColor(log.status)"
          :timestamp="log.createTime"
          placement="top"
        >
          <div class="log-item">
            <div class="log-head">
              <strong>{{ platformLabel(log.platform) }}</strong>
              <el-tag size="small" :type="statusTagType(log.status)">{{ log.status }}</el-tag>
              <span class="trigger">{{ log.triggerType === 'AUTO' ? '定时' : '手动' }}</span>
            </div>
            <div class="log-counts">
              总 {{ log.totalCount ?? 0 }} · 新 {{ log.createdCount ?? 0 }} · 改 {{ log.updatedCount ?? 0 }} · 失败 {{ log.failedCount ?? 0 }} · 耗时 {{ log.costMs ?? 0 }}ms
            </div>
            <div v-if="log.errorMessage" class="log-err">{{ log.errorMessage }}</div>
          </div>
        </el-timeline-item>
      </el-timeline>
    </el-drawer>
  </div>
</template>

<script setup lang="ts" name="TenantSso">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import request from '@/utils/request';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';

interface SsoConfig {
  id?: number | null;
  tenantId?: string;
  platform: string;
  appId?: string;
  appSecret?: string;
  corpId?: string;
  agentId?: string;
  redirectUri?: string;
  syncEnabled?: boolean;
  loginEnabled?: boolean;
  isDeptMaster?: boolean;
  extraConfig?: string;
}

interface SyncLog {
  id: number;
  tenantId?: string;
  platform: string;
  triggerType: string;
  status: string;
  totalCount?: number;
  createdCount?: number;
  updatedCount?: number;
  failedCount?: number;
  errorMessage?: string;
  costMs?: number;
  createTime?: string;
}

const route = useRoute();
const router = useRouter();

const tenantId = computed(() => String(route.query.tenantId ?? ''));

const platforms = [
  { code: 'dingtalk', label: '钉钉' },
  { code: 'wecom', label: '企业微信' },
  { code: 'feishu', label: '飞书' }
] as const;

const activeTab = ref<string>(platforms[0].code);
const loading = ref(false);

const emptyForm = (platform: string): SsoConfig => ({
  id: null,
  tenantId: tenantId.value || undefined,
  platform,
  appId: '',
  appSecret: '',
  corpId: '',
  agentId: '',
  redirectUri: '',
  syncEnabled: false,
  loginEnabled: false,
  isDeptMaster: false,
  extraConfig: ''
});

const forms = reactive<Record<string, SsoConfig>>({
  dingtalk: emptyForm('dingtalk'),
  wecom: emptyForm('wecom'),
  feishu: emptyForm('feishu')
});

const savingMap = reactive<Record<string, boolean>>({
  dingtalk: false, wecom: false, feishu: false
});

const formRefs = reactive<Record<string, ElFormInstance | null>>({
  dingtalk: null, wecom: null, feishu: null
});
const setFormRef = (code: string, el: ElFormInstance) => { formRefs[code] = el; };

const goBack = () => router.push({ path: '/system/tenant' });
const platformLabel = (code?: string) => platforms.find((p) => p.code === code)?.label ?? code ?? '-';

/** 加载当前租户所有平台配置 */
const loadList = async () => {
  loading.value = true;
  try {
    const params: Record<string, any> = {};
    if (tenantId.value) params.tenantId = tenantId.value;
    const res: any = await request({ url: '/system/tenant/sso/list', method: 'get', params });
    const list = (res?.data ?? []) as SsoConfig[];
    // 重置为空
    platforms.forEach((p) => {
      forms[p.code] = emptyForm(p.code);
    });
    list.forEach((cfg) => {
      if (forms[cfg.platform]) {
        forms[cfg.platform] = {
          ...emptyForm(cfg.platform),
          ...cfg,
          // 已保存的 secret 脱敏显示，不回写到表单
          appSecret: ''
        };
      }
    });
  } catch (e) {
    ElMessage.warning('加载 SSO 配置失败');
  } finally {
    loading.value = false;
  }
};

/** 保存单个平台配置 */
const handleSave = async (code: string) => {
  const bo = { ...forms[code] };
  if (!bo.appSecret) delete bo.appSecret; // 空值不提交
  savingMap[code] = true;
  try {
    const method = bo.id ? 'put' : 'post';
    await request({ url: '/system/tenant/sso', method, data: bo });
    ElMessage.success('保存成功');
    await loadList();
    activeTab.value = code;
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败');
  } finally {
    savingMap[code] = false;
  }
};

const handleDelete = async (code: string) => {
  const cfg = forms[code];
  if (!cfg.id) return;
  try {
    await ElMessageBox.confirm('确认删除该平台的 SSO 配置？', '系统提示', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    });
  } catch {
    return;
  }
  try {
    await request({ url: '/system/tenant/sso/' + cfg.id, method: 'delete' });
    ElMessage.success('已删除');
    await loadList();
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败');
  }
};

/* -------- 立即同步 -------- */
const syncDialog = reactive<{
  visible: boolean;
  platform: string;
  running: boolean;
  result: SyncLog | null;
  timer: number | null;
}>({
  visible: false,
  platform: 'dingtalk',
  running: false,
  result: null,
  timer: null
});

const openSyncDialog = () => {
  syncDialog.visible = true;
  syncDialog.platform = activeTab.value || 'dingtalk';
  syncDialog.running = false;
  syncDialog.result = null;
};

const syncResultType = computed(() => {
  const s = syncDialog.result?.status;
  if (s === 'SUCCESS') return 'success';
  if (s === 'PARTIAL') return 'warning';
  if (s === 'FAILED') return 'error';
  return 'info';
});

const runSync = async () => {
  if (!syncDialog.platform) {
    ElMessage.warning('请选择平台');
    return;
  }
  syncDialog.running = true;
  syncDialog.result = null;
  try {
    const params: Record<string, any> = { platform: syncDialog.platform };
    if (tenantId.value) params.tenantId = tenantId.value;
    await request({
      url: '/system/tenant/sso/sync',
      method: 'post',
      params
    });
    ElMessage.success('同步任务已提交');
    startPoll(syncDialog.platform);
  } catch (e: any) {
    syncDialog.running = false;
    ElMessage.error(e?.message || '同步触发失败');
  }
};

const startPoll = (platform: string) => {
  const start = Date.now();
  const maxMs = 60_000;
  if (syncDialog.timer) window.clearInterval(syncDialog.timer);
  syncDialog.timer = window.setInterval(async () => {
    try {
      const pollParams: Record<string, any> = { platform, pageNum: 1, pageSize: 1 };
      if (tenantId.value) pollParams.tenantId = tenantId.value;
      const res: any = await request({
        url: '/system/tenant/sso/sync/logs',
        method: 'get',
        params: pollParams
      });
      const rows = (res?.rows ?? []) as SyncLog[];
      const latest = rows[0];
      if (latest && (latest.status === 'SUCCESS' || latest.status === 'PARTIAL' || latest.status === 'FAILED')) {
        syncDialog.result = latest;
        syncDialog.running = false;
        if (syncDialog.timer) { window.clearInterval(syncDialog.timer); syncDialog.timer = null; }
        return;
      }
    } catch {
      /* ignore */
    }
    if (Date.now() - start > maxMs) {
      syncDialog.running = false;
      if (syncDialog.timer) { window.clearInterval(syncDialog.timer); syncDialog.timer = null; }
      ElMessage.warning('等待同步结果超时，请稍后从「同步日志」查看');
    }
  }, 2000);
};

/* -------- 同步日志 -------- */
const logsDrawer = reactive<{
  visible: boolean;
  loading: boolean;
  platform: string | undefined;
  rows: SyncLog[];
}>({
  visible: false,
  loading: false,
  platform: undefined,
  rows: []
});

const openLogsDrawer = () => {
  logsDrawer.visible = true;
  loadLogs();
};

const loadLogs = async () => {
  logsDrawer.loading = true;
  try {
    const params: Record<string, any> = { pageNum: 1, pageSize: 20 };
    if (logsDrawer.platform) params.platform = logsDrawer.platform;
    if (tenantId.value) params.tenantId = tenantId.value;
    const res: any = await request({
      url: '/system/tenant/sso/sync/logs',
      method: 'get',
      params
    });
    logsDrawer.rows = (res?.rows ?? []) as SyncLog[];
  } catch {
    logsDrawer.rows = [];
  } finally {
    logsDrawer.loading = false;
  }
};

const statusTagType = (s?: string): 'success' | 'warning' | 'danger' | 'info' => {
  if (s === 'SUCCESS') return 'success';
  if (s === 'PARTIAL') return 'warning';
  if (s === 'FAILED') return 'danger';
  return 'info';
};
const timelineColor = (s?: string): 'primary' | 'success' | 'warning' | 'danger' | 'info' => {
  if (s === 'SUCCESS') return 'success';
  if (s === 'PARTIAL') return 'warning';
  if (s === 'FAILED') return 'danger';
  return 'primary';
};

onMounted(() => {
  loadList();
});
onBeforeUnmount(() => {
  if (syncDialog.timer) window.clearInterval(syncDialog.timer);
});
</script>

<style scoped>
.header-actions {
  display: flex;
  gap: 8px;
  margin: 8px 0 16px;
}
.tabs-card { padding: 0; }
.sso-tabs { padding: 0 16px; }
.tab-body { padding: 16px 0 8px; }
.sso-form { max-width: 720px; }
.form-hint {
  font-size: 12px;
  color: var(--text-muted, #9aa0ad);
  margin-top: 4px;
  line-height: 1.4;
}
.dept-master { display: flex; align-items: center; gap: 12px; }
.logs-toolbar { display: flex; gap: 8px; margin-bottom: 16px; }
.log-item { line-height: 1.6; }
.log-head { display: flex; align-items: center; gap: 8px; }
.log-head .trigger { font-size: 12px; color: var(--text-muted, #9aa0ad); }
.log-counts { font-size: 12px; color: var(--text-muted, #707784); margin-top: 2px; }
.log-err { color: var(--el-color-danger, #f56c6c); font-size: 12px; margin-top: 4px; word-break: break-all; }
.sync-result { font-size: 13px; line-height: 1.8; }
.sync-result .err { color: var(--el-color-danger); margin-top: 6px; }
</style>
