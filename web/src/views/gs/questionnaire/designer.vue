<template>
  <div class="app-container p-2 gs-designer-page">
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_QUESTIONNAIRE" type="warning" show-icon :closable="false" class="mb-2" />
    <el-alert v-else-if="!questionnaireId" title="缺少问卷编号，请从问卷列表进入设计器" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard tier="lowest" class="toolbar-card">
        <div class="toolbar">
          <el-button icon="ArrowLeft" @click="goBack">返回问卷列表</el-button>
          <div class="toolbar__title">
            <b>{{ detail?.questionnaireName ?? '问卷设计器' }}</b>
            <el-tag v-if="detail" size="small" type="info">{{ scoreModeLabel(detail.scoreMode) }}</el-tag>
            <el-tag v-if="detail" size="small" :type="detail.latestVersionNo > 0 ? 'success' : 'info'">
              {{ detail.latestVersionNo > 0 ? '已发布 v' + detail.latestVersionNo : '未发布' }}
            </el-tag>
            <el-tag v-if="detail" size="small" :type="trialPassed ? 'success' : 'warning'">{{ trialPassed ? '草稿已试填' : '草稿未试填' }}</el-tag>
          </div>
          <div class="toolbar__actions">
            <el-button v-hasPermi="['gs:questionnaire:edit']" type="primary" :loading="saving" :disabled="!canEdit" @click="handleSave">保存草稿</el-button>
            <el-button v-hasPermi="['gs:questionnaire:edit']" :disabled="!canEdit" @click="handleTrial">试填</el-button>
            <el-button v-hasPermi="['gs:questionnaire:publish']" type="success" :disabled="!canEdit" @click="handlePublish">发布</el-button>
          </div>
        </div>
        <div class="toolbar__tip">
          先拖入“模块”，再把题目拖进模块。画布按手机样式显示。选中题目后在右侧设置选项分值、计分与显示、跳转。模块和题目的标识由系统生成。
        </div>
      </SurfaceCard>

      <el-alert v-if="loadIssues.length" type="error" show-icon :closable="false" class="mb-2" title="草稿无法载入，为避免覆盖已有内容，已禁止保存">
        <div v-for="(m, i) in loadIssues" :key="i">{{ m }}</div>
      </el-alert>

      <div v-if="alive" v-loading="loading" class="designer-wrap">
        <FcDesigner
          ref="designerRef"
          :menu="menu"
          :config="config"
          height="100%"
          @copy="afterCopy"
          @paste-rule="afterCopy"
        />
      </div>
    </template>

    <TrialPanel v-model="trialOpen" :questionnaire-id="questionnaireId" :contract="trialContract" @passed="trialPassed = true" />

    <el-dialog v-model="problems.visible" :title="problems.title" width="620px" append-to-body>
      <ol class="problem-list">
        <li v-for="(m, i) in problems.items" :key="i">{{ m }}</li>
      </ol>
      <template #footer>
        <el-button type="primary" @click="problems.visible = false">知道了</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="GsQuestionnaireDesigner" lang="ts">
// 本页是设计器的唯一入口：@form-create/vant-designer、@form-create/vant、vant 只在这里（及 kit 目录）被引用，
// 构建时随本页进入独立分包。
import FcDesigner from '@form-create/vant-designer';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { getQuestionnaire, publishQuestionnaire, saveQuestionnaireDraft } from '@/api/gs/questionnaire';
import { QuestionnaireDetail } from '@/api/gs/questionnaire/types';
import { BRAND_TENANT_TIP_QUESTIONNAIRE, isDefaultTenant } from '../common/tenant';
import { scoreModeLabel } from './status';
import { DESIGNER_PATH } from './designerPath';
import { ContractModule, ConvertError, contractToDesigner, findScriptMarkers, designerToContract, flattenQuestions, newField } from './schema/convert';
import { buildConfig, buildMenu, fixCopiedFields, installDesigner, registerGsDragRules } from './kit/designerConfig';
import { mountVantStyle, unmountVantStyle } from './kit/vantStyle';
import TrialPanel from './kit/TrialPanel.vue';

const instance = getCurrentInstance() as ComponentInternalInstance;
const { proxy } = instance;
installDesigner(instance.appContext.app);

const route = useRoute();
const router = useRouter();

const defaultTenant = computed(() => isDefaultTenant());
const questionnaireId = computed(() => String(route.query.id ?? ''));

const menu = buildMenu();
const config = buildConfig();

const designerRef = ref<any>();
const alive = ref(true);
const detail = ref<QuestionnaireDetail>();
const loadIssues = ref<string[]>([]);
const loading = ref(false);
const saving = ref(false);
const trialPassed = ref(false);
const trialOpen = ref(false);
const trialContract = ref<ContractModule[]>([]);
const problems = reactive({ visible: false, title: '', items: [] as string[] });

// 设计器会覆盖 document.body.ondrop 与 window.onbeforeunload，离开时还原
const savedBodyDrop = document.body.ondrop;
const savedBeforeUnload = window.onbeforeunload;
const restoreGlobals = () => {
  document.body.ondrop = savedBodyDrop;
  window.onbeforeunload = savedBeforeUnload;
};

let snapshot = '';
let loadedId = '';
let vantMounted = false;

const canEdit = computed(() => !!detail.value && loadIssues.value.length === 0);

const showProblems = (title: string, items: string[]) => {
  problems.title = title;
  problems.items = items;
  problems.visible = true;
};

/** 后端返回的多行问题（服务异常的 msg）逐条列出；其他错误已由请求层提示 */
const showServerProblems = (title: string, e: unknown) => {
  if (e instanceof Error && e.message) {
    const lines = e.message.split(/\r?\n/).filter((s) => s.trim());
    if (lines.length) showProblems(title, lines);
  }
};

const waitDesigner = async (): Promise<any> => {
  for (let i = 0; i < 50; i++) {
    await nextTick();
    if (designerRef.value) return designerRef.value;
    await new Promise((r) => setTimeout(r, 40));
  }
  return undefined;
};

const takeSnapshot = () => {
  setTimeout(() => {
    try {
      snapshot = designerRef.value?.getJson?.() ?? '';
    } catch {
      snapshot = '';
    }
  }, 400);
};

const isDirty = () => {
  try {
    return !!designerRef.value && !!snapshot && designerRef.value.getJson() !== snapshot;
  } catch {
    return false;
  }
};

const load = async () => {
  if (defaultTenant.value || !questionnaireId.value) return;
  loading.value = true;
  loadIssues.value = [];
  detail.value = undefined;
  try {
    const res = await getQuestionnaire(questionnaireId.value);
    detail.value = res.data;
    trialPassed.value = !!res.data.trialPassed;
    const d = await waitDesigner();
    if (!d) return;
    registerGsDragRules(d);
    const hits = findScriptMarkers(res.data.schema ?? []);
    if (hits.length) {
      loadIssues.value = hits.map((h) => `草稿含有不允许的脚本内容，已拒绝载入：${h}`);
      return;
    }
    let rules: Record<string, any>[];
    try {
      rules = contractToDesigner(res.data.schema ?? []);
    } catch (e) {
      loadIssues.value = e instanceof ConvertError ? e.issues : [String(e)];
      return;
    }
    if (!rules.length) {
      // 新问卷先放一个空模块，省得先拖一次
      rules = contractToDesigner([{ type: 'gsModule', field: newField('m'), title: '模块1', children: [] }]);
    }
    d.setRule(rules);
    loadedId = questionnaireId.value;
    takeSnapshot();
  } finally {
    loading.value = false;
  }
};

/** 把设计器规则转成契约；有问题时列出全部并返回空 */
const buildContract = (): ContractModule[] | undefined => {
  try {
    return designerToContract(designerRef.value.getRule());
  } catch (e) {
    if (e instanceof ConvertError) {
      showProblems('结构有问题，未保存', e.issues);
      return undefined;
    }
    throw e;
  }
};

const fieldsOf = (rules: unknown) => flattenQuestions(rules).map((q) => q.field).join(',');

/** 保存草稿；成功返回保存的契约 */
const saveDraft = async (): Promise<ContractModule[] | undefined> => {
  if (!designerRef.value) return undefined;
  const contract = buildContract();
  if (!contract) return undefined;
  saving.value = true;
  try {
    await saveQuestionnaireDraft(questionnaireId.value, contract);
    trialPassed.value = false;
    // 导出时若补换了不合规的标识，把设计器同步成保存后的样子
    if (fieldsOf(designerRef.value.getRule()) !== fieldsOf(contract)) {
      designerRef.value.setRule(contractToDesigner(contract));
    }
    takeSnapshot();
    return contract;
  } catch (e) {
    showServerProblems('保存草稿失败', e);
    return undefined;
  } finally {
    saving.value = false;
  }
};

const handleSave = async () => {
  if (await saveDraft()) proxy?.$modal.msgSuccess('草稿已保存');
};

const handleTrial = async () => {
  const contract = await saveDraft();
  if (!contract) return;
  trialContract.value = contract;
  trialOpen.value = true;
};

const handlePublish = async () => {
  const contract = await saveDraft();
  if (!contract) return;
  await proxy?.$modal.confirm('发布后生成新的版本，已发布的版本不能再修改。确认发布？');
  try {
    const res = await publishQuestionnaire(questionnaireId.value);
    proxy?.$modal.msgSuccess('发布成功，版本 v' + res.data.versionNo);
    if (detail.value) detail.value.latestVersionNo = res.data.versionNo;
  } catch (e) {
    showServerProblems('发布检查未通过', e);
  }
};

/** 复制、粘贴后把复制品的标识改成 q_/m_ 前缀的新标识 */
const afterCopy = () => {
  setTimeout(() => fixCopiedFields(designerRef.value), 30);
};

const goBack = () => {
  if (window.history.state?.back) router.back();
  else router.push('/gs-questionnaire/questionnaire');
};

const mountStyle = () => {
  if (!vantMounted) {
    mountVantStyle();
    vantMounted = true;
  }
};
const unmountStyle = () => {
  if (vantMounted) {
    unmountVantStyle();
    vantMounted = false;
  }
};

onBeforeRouteLeave(async () => {
  if (!isDirty()) return true;
  try {
    await ElMessageBox.confirm('有未保存的修改，离开后会丢失，确认离开？', '提示', { type: 'warning' });
    return true;
  } catch {
    return false;
  }
});

// 问卷编号变化（同一页面换一张问卷）时重新载入
watch(questionnaireId, (id, old) => {
  if (id && id !== old && route.path === DESIGNER_PATH) load();
});

onMounted(() => {
  mountStyle();
  load();
});

// 被缓存的页面：离开时卸载设计器（它会在 document 上监听键盘），回来时重新载入
onActivated(() => {
  mountStyle();
  if (!alive.value) {
    alive.value = true;
    load();
  } else if (loadedId && loadedId !== questionnaireId.value) {
    load();
  }
});
onDeactivated(() => {
  alive.value = false;
  loadedId = '';
  unmountStyle();
  setTimeout(restoreGlobals, 0);
});
onBeforeUnmount(() => {
  unmountStyle();
  restoreGlobals();
});
</script>

<style>
/* 以下样式作用于设计器画布里的自定义组件，类名都带 gs- 前缀 */
.gs-module {
  border: 1px dashed var(--el-border-color, #dcdfe6);
  border-radius: 6px;
  margin: 8px 0;
  background: var(--el-fill-color-lighter, #fafafa);
}
.gs-module__title {
  padding: 6px 10px;
  font-weight: 600;
  font-size: 13px;
  color: var(--el-text-color-primary, #303133);
  border-bottom: 1px dashed var(--el-border-color, #dcdfe6);
}
.gs-module__body { min-height: 60px; padding: 4px 6px; }
.gs-attachment {
  border: 1px dashed var(--el-border-color, #dcdfe6);
  border-radius: 6px;
  padding: 10px;
  text-align: center;
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
}
.gs-attachment__kind { font-size: 13px; color: var(--el-text-color-regular, #606266); margin-bottom: 2px; }
</style>

<style scoped>
.gs-designer-page { display: flex; flex-direction: column; height: 100%; }
.toolbar-card { margin-bottom: 12px; }
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.toolbar__title { display: flex; align-items: center; gap: 8px; flex: 1; min-width: 200px; }
.toolbar__actions { display: flex; gap: 8px; }
.toolbar__tip { margin-top: 8px; font-size: 12px; color: var(--el-text-color-secondary); }
.designer-wrap { flex: 1; min-height: 320px; border: 1px solid var(--el-border-color-light); border-radius: 8px; overflow: hidden; }
.designer-wrap :deep(._fc-designer) { min-height: 0; }
/* 覆盖拖拽容器的 break-all，保留短英文和括号，超长单词才在行内拆分。 */
.designer-wrap :deep(.gs-module__body .fc-form-title) { word-break: normal; overflow-wrap: anywhere; }
/* 去掉后台全局 aside 留白，让配置列按扣除滚动条后的实际宽度布局。 */
.designer-wrap :deep(.el-aside) { padding: 0; margin-bottom: 0; }
.designer-wrap :deep(._fc-r-config) { grid-template-columns: minmax(0, 1fr); }
.problem-list { margin: 0; padding-left: 20px; line-height: 1.9; max-height: 60vh; overflow: auto; }
</style>
