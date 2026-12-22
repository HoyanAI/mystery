<template>
  <div class="app-container p-2 gs-designer-page" :class="{ 'is-maximized': maximized }">
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_QUESTIONNAIRE" type="warning" show-icon :closable="false" class="mb-2" />
    <el-alert v-else-if="!questionnaireId" title="缺少问卷编号，请从问卷列表进入设计器" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <SurfaceCard tier="lowest" class="toolbar-card">
        <div class="toolbar">
          <el-button icon="ArrowLeft" @click="goBack">返回问卷列表</el-button>
          <div class="toolbar__title">
            <b>{{ metadata.name || '问卷设计器' }}</b>
            <el-button
              v-if="detail"
              v-hasPermi="['gs:questionnaire:edit']"
              link
              type="primary"
              icon="Edit"
              aria-label="修改问卷名称"
              :disabled="!canEdit"
              @click="rename"
            />
            <el-tag v-if="detail" size="small" :type="detail.latestVersionNo > 0 ? 'success' : 'info'">
              {{ detail.latestVersionNo > 0 ? '已发布 v' + detail.latestVersionNo : '未发布' }}
            </el-tag>
            <el-tag v-if="detail" size="small" :type="effectiveTrialPassed ? 'success' : 'warning'">
              {{ structureDirty || modeDirty ? '草稿待保存' : effectiveTrialPassed ? '草稿已试填' : '草稿未试填' }}
            </el-tag>
            <div v-if="detail" class="score-mode">
              <label for="questionnaire-score-mode">计分方式</label>
              <el-select id="questionnaire-score-mode" :model-value="metadata.mode" :disabled="!canEdit" class="mode-select" @change="changeMode">
                <el-option v-for="option in SCORE_MODES" :key="option.value" :label="scoreModeLabel(option.value)" :value="option.value">
                  {{ option.label }}
                </el-option>
              </el-select>
              <span class="score-mode__hint">{{ metadata.mode === 'weighted' ? '将各题得分率按权重求平均' : '实得分合计 ÷ 满分合计 × 100' }}</span>
            </div>
          </div>
          <div class="toolbar__actions">
            <el-button v-hasPermi="['gs:questionnaire:edit']" type="primary" :loading="saving" :disabled="!canEdit" @click="handleSave">保存草稿</el-button>
            <el-button v-hasPermi="['gs:questionnaire:edit']" :disabled="!canEdit" @click="handleTrial">试填</el-button>
            <el-button v-hasPermi="['gs:questionnaire:publish']" :disabled="!canEdit" @click="handlePublish">发布</el-button>
            <el-button :icon="maximized ? 'CopyDocument' : 'FullScreen'" @click="maximized = !maximized">{{ maximized ? '恢复' : '最大化' }}</el-button>
          </div>
        </div>
      </SurfaceCard>

      <el-alert v-if="loadIssues.length" type="error" show-icon :closable="false" class="mb-2" title="草稿无法载入，为避免覆盖已有内容，已禁止保存">
        <div v-for="(m, i) in loadIssues" :key="i">{{ m }}</div>
      </el-alert>

      <div v-if="alive" v-loading="loading || saving" class="designer-wrap" :class="`compact-${compactPane}`">
        <FcDesigner
          ref="designerRef"
          :menu="menu"
          :config="config"
          height="100%"
          @active="activateQuestion"
          @copy="afterCopy"
          @paste-rule="afterCopy"
        >
          <template #handle>
            <div class="canvas-tools">
              <el-button v-if="designerRef?.hiddenLeft" link type="primary" @click="designerRef.hiddenLeft = false">组件／大纲</el-button>
              <el-button class="compact-button" link type="primary" @click="toggleCompactPane('left')">组件／大纲</el-button>
              <span>编辑画布</span>
              <el-button link icon="Top" aria-label="上移题目" :disabled="!canMove(-1)" @click="moveQuestion(-1)" />
              <el-button link icon="Bottom" aria-label="下移题目" :disabled="!canMove(1)" @click="moveQuestion(1)" />
              <el-button link icon="CopyDocument" aria-label="复制题目" :disabled="!selectedItem" @click="useQuestionTool('copy')" />
              <el-button link icon="Delete" aria-label="删除题目" :disabled="!selectedItem" @click="useQuestionTool('delete')" />
              <el-button v-if="designerRef?.hiddenRight" link type="primary" @click="designerRef.hiddenRight = false">题目配置</el-button>
              <el-button class="compact-button" link type="primary" @click="toggleCompactPane('right')">题目配置</el-button>
            </div>
          </template>
        </FcDesigner>
      </div>
      <footer class="designer-footer" aria-live="polite">
        <span>{{ modules.length }} 个模块</span>
        <span>{{ totals.questions }} 道题</span>
        <span>{{ totals.scored }} 道计分题</span>
        <el-tooltip content="合计所有模块中分值大于 0 的题，包含隐藏题和可能跳过的题，不应用权重。">
          <span tabindex="0">配置分值合计 <strong>{{ totals.points }}</strong> 分 <el-icon><InfoFilled /></el-icon></span>
        </el-tooltip>
      </footer>
    </template>

    <TrialPanel v-model="trialOpen" :questionnaire-id="questionnaireId" :contract="trialContract" @passed="trialPassed = true" />

    <el-dialog v-model="problems.visible" :title="problems.title" width="min(620px, 96vw)" append-to-body>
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
import { getQuestionnaire, publishQuestionnaire, saveQuestionnaireDraft, updateQuestionnaire } from '@/api/gs/questionnaire';
import { QuestionnaireDetail } from '@/api/gs/questionnaire/types';
import { checkPermi } from '@/utils/permission';
import { BRAND_TENANT_TIP_QUESTIONNAIRE, isDefaultTenant } from '../common/tenant';
import { SCORE_MODES, scoreModeLabel } from './status';
import { DESIGNER_PATH, PROJECT_LIST_PATH, QUESTIONNAIRE_LIST_PATH } from './designerPath';
import { ContractModule, ConvertError, contractToDesigner, findScriptMarkers, designerToContract, flattenQuestions, newField, isQuestionType, type AnyRule } from './schema/convert';
import { buildConfig, buildMenu, designerModules, fixCopiedFields, installDesigner, registerGsDragRules, unwrapDesignerRule } from './kit/designerConfig';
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
const metadata = reactive({ name: '', mode: '' });
const maximized = ref(false);
const compactPane = ref<'left' | 'right' | ''>('');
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

const snapshot = ref('');
let loadedId = '';
let loadSequence = 0;
let hasSavedSchema = false;
let vantMounted = false;

const canEdit = computed(() => !!detail.value && !loading.value && !saving.value && !loadIssues.value.length && checkPermi(['gs:questionnaire:edit']));
const nameDirty = computed(() => !!detail.value && metadata.name !== detail.value.questionnaireName);
const modeDirty = computed(() => !!detail.value && metadata.mode !== detail.value.scoreMode);
const structureDirty = computed(() => {
  try {
    return !!snapshot.value && !!designerRef.value && designerRef.value.getJson() !== snapshot.value;
  } catch {
    return false;
  }
});
const effectiveTrialPassed = computed(() => trialPassed.value && !modeDirty.value && !structureDirty.value);
const isDirty = () => nameDirty.value || modeDirty.value || structureDirty.value;

const modules = computed(() => designerModules(designerRef.value));
const liveQuestions = computed(() => modules.value.flatMap(({ children }) =>
  children.map(unwrapDesignerRule).filter(rule => isQuestionType(rule?.type))
));
const totals = computed(() => {
  const scores = liveQuestions.value.map(rule => Number(rule.gs?.score) || 0).filter(score => score > 0);
  return { questions: liveQuestions.value.length, scored: scores.length, points: scores.reduce((sum, score) => sum + Math.round(score * 100), 0) / 100 };
});
const selectedItem = computed(() => {
  const designer = designerRef.value;
  const selected = designer?.activeRule;
  if (!isQuestionType(selected?.type)) return undefined;
  for (const { children } of modules.value) {
    const index = children.findIndex(item => unwrapDesignerRule(item) === selected);
    if (index >= 0) return { rule: selected, children, index };
  }
});
const canMove = (direction: number) => {
  const item = selectedItem.value;
  return !!item && !!item.children[item.index + direction];
};
const moveQuestion = (direction: number) => {
  const item = selectedItem.value;
  if (!item || !canMove(direction)) return;
  const [moving] = item.children.splice(item.index, 1);
  item.children.splice(item.index + direction, 0, moving);
  const designer = designerRef.value;
  designer.addOperationRecord();
  designer.updateTree();
  activateQuestion(item.rule);
};
const useQuestionTool = async (tool: 'copy' | 'delete') => {
  const item = selectedItem.value;
  if (!item) return;
  if (tool === 'delete') {
    try {
      await ElMessageBox.confirm(`确认删除「${item.rule.title || '未命名题目'}」？`, '删除题目', { type: 'warning' });
    } catch {
      return;
    }
  }
  if (selectedItem.value?.rule === item.rule) designerRef.value.toolHandle(item.rule, tool);
};
const activateQuestion = (rule: AnyRule) => {
  compactPane.value = '';
  nextTick(() => {
    const element = rule.__fc__?.parent?.exportEl?.$el as HTMLElement | undefined;
    element?.scrollIntoView({ block: 'nearest', inline: 'nearest' });
  });
};
const toggleCompactPane = (pane: 'left' | 'right') => {
  const designer = designerRef.value;
  if (!designer) return;
  if (pane === 'left') designer.hiddenLeft = false;
  else designer.hiddenRight = false;
  compactPane.value = compactPane.value === pane ? '' : pane;
};

// 根据实时规则在设计器的题名旁显示分值。只装饰画布 DOM，不写入问卷结构。
watchEffect(() => {
  const entries = liveQuestions.value.map(rule => ({
    element: rule.__fc__?.parent?.exportEl?.$el as HTMLElement | undefined,
    score: Number(rule.gs?.score) || 0
  }));
  for (const { element, score } of entries) {
    const title = element?.querySelector('.fc-form-title');
    if (score > 0) title?.setAttribute('data-gs-score', `${score} 分`);
    else title?.removeAttribute('data-gs-score');
  }
}, { flush: 'post' });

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

const load = async () => {
  if (defaultTenant.value || !questionnaireId.value) return;
  const id = questionnaireId.value;
  const seq = ++loadSequence;
  loading.value = true;
  loadedId = '';
  loadIssues.value = [];
  detail.value = undefined;
  trialOpen.value = false;
  snapshot.value = '';
  metadata.name = '';
  metadata.mode = '';
  try {
    const res = await getQuestionnaire(id);
    if (seq !== loadSequence) return;
    if (route.query.projectId && String(res.data.projectId) !== route.query.projectId) {
      loadIssues.value = ['此问卷不属于当前项目'];
      designerRef.value?.setRule([]);
      return;
    }
    detail.value = res.data;
    metadata.name = res.data.questionnaireName;
    metadata.mode = res.data.scoreMode;
    trialPassed.value = !!res.data.trialPassed;
    const d = await waitDesigner();
    if (!d || seq !== loadSequence) return;
    d.setRule([]);
    registerGsDragRules(d, () => proxy?.$modal.msgWarning('请先添加模块'));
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
    hasSavedSchema = rules.length > 0;
    if (!hasSavedSchema) {
      // 新问卷先放一个空模块，省得先拖一次
      rules = contractToDesigner([{ type: 'gsModule', field: newField('m'), title: '模块1', children: [] }]);
    }
    d.setRule(rules);
    await nextTick();
    if (seq !== loadSequence) return;
    loadedId = id;
    snapshot.value = d.getJson();
  } finally {
    if (seq === loadSequence) loading.value = false;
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

const rename = async () => {
  try {
    const { value } = await ElMessageBox.prompt('请输入问卷名称', '修改问卷名称', {
      inputValue: metadata.name,
      inputValidator: (value: string) => !!value?.trim() && value.trim().length <= 100 || '请输入 1 到 100 个字符',
      inputPlaceholder: '问卷名称'
    });
    metadata.name = value.trim();
  } catch {
    // 取消时保留原名。
  }
};

const changeMode = async (mode: string) => {
  if (mode === metadata.mode) return;
  try {
    await ElMessageBox.confirm(
      `切换到「${scoreModeLabel(mode)}」会改变成绩计算方式。题目与权重会保留，保存后需要重新试填。`,
      '切换计分模式', { type: 'warning', confirmButtonText: '确认切换' }
    );
    metadata.mode = mode;
  } catch {
    // 取消时保留原模式。
  }
};

/** 保存草稿；成功返回保存的契约 */
const saveDraft = async (): Promise<ContractModule[] | undefined> => {
  if (!designerRef.value || !canEdit.value || !detail.value) return undefined;
  const id = loadedId;
  const d = designerRef.value;
  const needsDraft = structureDirty.value || (!hasSavedSchema && !nameDirty.value && !modeDirty.value);
  const contract = buildContract();
  if (!contract) return undefined;
  saving.value = true;
  try {
    if (needsDraft) {
      const submittedJson = d.getJson();
      await saveQuestionnaireDraft(id, contract);
      if (id !== loadedId) return undefined;
      hasSavedSchema = true;
      if (d.getJson() === submittedJson && fieldsOf(d.getRule()) !== fieldsOf(contract)) {
        d.setRule(contractToDesigner(contract));
        await nextTick();
        snapshot.value = d.getJson();
      } else {
        snapshot.value = submittedJson;
      }
      trialPassed.value = false;
    }
    if (nameDirty.value || modeDirty.value) {
      const { name: questionnaireName, mode: scoreMode } = metadata;
      await updateQuestionnaire({ questionnaireId: id, questionnaireName, scoreMode });
      if (id !== loadedId || !detail.value) return undefined;
      if (detail.value.scoreMode !== scoreMode) trialPassed.value = false;
      detail.value = { ...detail.value, questionnaireName, scoreMode };
    }
    const { data } = await getQuestionnaire(id);
    if (id !== loadedId) return undefined;
    trialPassed.value = !!data.trialPassed;
    detail.value = data;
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
  try {
    await proxy?.$modal.confirm('发布后生成新的版本，已发布的版本不能再修改。确认发布？');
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
  const projectReturn = typeof route.query.projectReturn === 'string' ? router.resolve(route.query.projectReturn) : undefined;
  const target = projectReturn?.path === PROJECT_LIST_PATH && projectReturn.query.projectId === route.query.projectId
    ? projectReturn.fullPath
    : QUESTIONNAIRE_LIST_PATH;
  if (window.history.state?.back === target) router.back();
  else router.push(target);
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

const confirmLeaving = async () => {
  if (!isDirty()) return true;
  try {
    await ElMessageBox.confirm('有未保存的修改，离开后会丢失，确认离开？', '提示', { type: 'warning' });
    return true;
  } catch {
    return false;
  }
};
onBeforeRouteLeave(confirmLeaving);
onBeforeRouteUpdate((to, from) =>
  to.query.id === from.query.id && to.query.projectId === from.query.projectId ? true : confirmLeaving()
);

// 问卷编号变化（同一页面换一张问卷）时重新载入
watch([questionnaireId, () => route.query.projectId], ([id]) => {
  if (id && route.path === DESIGNER_PATH) load();
});

const beforeUnload = (event: BeforeUnloadEvent) => {
  if (route.path === DESIGNER_PATH && isDirty()) {
    event.preventDefault();
    event.returnValue = '';
  }
};
onMounted(() => {
  window.addEventListener('beforeunload', beforeUnload);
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
  loadSequence++;
  alive.value = false;
  maximized.value = false;
  loadedId = '';
  unmountStyle();
  setTimeout(restoreGlobals, 0);
});
onBeforeUnmount(() => {
  loadSequence++;
  window.removeEventListener('beforeunload', beforeUnload);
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
  font-size: 16px;
  color: var(--el-text-color-primary, #303133);
  border-bottom: 1px dashed var(--el-border-color, #dcdfe6);
}
.gs-module__body { min-height: 60px; padding: 4px 6px; }
.gs-attachment {
  border: 1px dashed var(--el-border-color, #dcdfe6);
  border-radius: 6px;
  padding: 10px;
  text-align: center;
  font-size: 14px;
  color: var(--el-text-color-secondary, #909399);
}
.gs-attachment__kind { font-size: 15px; color: var(--el-text-color-regular, #606266); margin-bottom: 2px; }
</style>

<style scoped>
.gs-designer-page { display: flex; flex-direction: column; height: 100%; }
.gs-designer-page.is-maximized {
  position: fixed;
  inset: 0;
  z-index: 1900;
  height: 100dvh;
  background: var(--el-bg-color-page);
}
.toolbar-card { margin-bottom: 12px; }
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.toolbar__title { display: flex; align-items: center; gap: 8px; flex: 1 1 350px; min-width: 0; flex-wrap: wrap; }
.toolbar__title b { font-size: 18px; overflow-wrap: anywhere; }
.toolbar :deep(.el-tag) { font-size: 13px; }
.toolbar__actions { display: flex; gap: 8px; flex-wrap: wrap; }
.toolbar__actions :deep(.el-button + .el-button) { margin-left: 0; }
.score-mode { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 10px; font-size: 15px; }
.mode-select { width: 106px; }
.score-mode__hint { font-size: 14px; color: var(--el-text-color-regular); }
.designer-wrap {
  position: relative;
  flex: 1 1 0;
  min-height: 0;
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
  overflow: hidden;
  container-type: inline-size;
}
.designer-wrap :deep(._fc-designer) { min-height: 0; }
.designer-wrap :deep(._fc-m) { min-width: 0; }
.designer-wrap :deep(._fc-m-con) { padding: 12px; min-width: 0; background: var(--el-fill-color-light); }
.designer-wrap :deep(._fc-m-con > a) { display: none; }
.designer-wrap :deep(._fc-m-drag.mobile) {
  --van-cell-font-size: 16px;
  width: 100%;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  background: var(--el-bg-color);
}
.designer-wrap :deep(._fc-m-tools) { height: auto; min-height: 44px; flex-wrap: wrap; gap: 4px; }
.designer-wrap :deep(._fc-m-tools-r) { flex-wrap: wrap; }
.canvas-tools { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; color: var(--el-text-color-regular); }
.canvas-tools :deep(.el-button + .el-button) { margin-left: 0; }
.designer-footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 28px;
  padding: 16px;
  color: var(--el-text-color-regular);
  font-size: 16px;
  line-height: 24px;
}
.designer-footer strong { font-size: 18px; color: var(--el-color-primary); }
.designer-footer .el-icon { vertical-align: middle; }
/* 覆盖拖拽容器的 break-all，保留短英文和括号，超长单词才在行内拆分。 */
.designer-wrap :deep(.gs-module__body .fc-form-title) { word-break: normal; overflow-wrap: anywhere; }
.designer-wrap :deep(.fc-form-title[data-gs-score]::after) {
  content: attr(data-gs-score);
  margin-inline-start: 8px;
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 14px;
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  white-space: nowrap;
}
/* 去掉后台全局 aside 留白，让配置列按扣除滚动条后的实际宽度布局。 */
.designer-wrap :deep(.el-aside) { padding: 0; margin-bottom: 0; }
/* 以设计器可用宽度为准，覆盖 form-create 写入两侧栏的行内宽度。 */
.designer-wrap :deep(._fc-l) { --el-aside-width: clamp(228px, 17cqi, 384px) !important; }
.designer-wrap :deep(._fc-r) { --el-aside-width: clamp(348px, 24cqi, 544px) !important; }
.designer-wrap :deep(._fc-l-group ._fc-l-list) { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.designer-wrap :deep(._fc-r-config) { grid-template-columns: minmax(0, 1fr); }
.designer-wrap :deep(:is(._fc-l-tab, ._fc-l-title, ._fc-r-tab, .el-divider__text)) { font-size: 16px; }
.designer-wrap :deep(:is(._fc-l-name, ._fd-tree-node__label)) { font-size: 15px; }
.designer-wrap :deep(._fc-r :is(.gs-cfg, .gs-opts)) { width: 100%; min-width: 0; }
.designer-wrap :deep(._fc-r :is(._fc-r-title, ._fd-ci-label, .el-form-item__label, .gs-cfg__item > label)) { font-size: 15px; }
.designer-wrap :deep(._fc-r :is(.el-input, .el-textarea, .el-select__wrapper, .el-checkbox__label, .el-tag, .el-button,
  .gs-cfg__tip, .gs-cfg__jump-label, .gs-opts__head)) { font-size: 14px; }
.canvas-tools .compact-button { display: none; }
@container (max-width: 920px) {
  .canvas-tools .compact-button { display: inline-flex; }
  .designer-wrap :deep(._fc-l),
  .designer-wrap :deep(._fc-r) {
    position: absolute;
    inset-block: 48px 0;
    width: min(var(--el-aside-width), 88%);
    z-index: 3;
    background: var(--el-bg-color);
    box-shadow: var(--el-box-shadow-light);
  }
  .designer-wrap :deep(._fc-l) { left: 0; }
  .designer-wrap :deep(._fc-r) { right: 0; }
  .designer-wrap:not(.compact-left) :deep(._fc-l),
  .designer-wrap:not(.compact-right) :deep(._fc-r),
  .designer-wrap :deep(._fc-l-open),
  .designer-wrap :deep(._fc-r-open) { display: none; }
}
.problem-list { margin: 0; padding-left: 20px; line-height: 1.9; max-height: 60vh; overflow: auto; }
</style>
