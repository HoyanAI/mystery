<template>
  <div class="app-container gs-designer-page gs-designer-theme" :class="{ 'is-maximized': maximized }">
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_QUESTIONNAIRE" type="warning" show-icon :closable="false" class="mb-2" />
    <el-alert v-else-if="!questionnaireId" title="缺少问卷编号，请从问卷列表进入设计器" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <div class="toolbar-card">
        <div class="toolbar">
          <el-button icon="ArrowLeft" text @click="goBack">{{ projectReturn ? '返回项目' : '返回问卷列表' }}</el-button>
          <div class="toolbar__title">
            <el-tooltip :content="metadata.name || '问卷设计器'" placement="bottom-start">
              <h1 tabindex="0">{{ metadata.name || '问卷设计器' }}</h1>
            </el-tooltip>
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
            <span v-if="detail && !loading && !loadIssues.length" class="draft-state" aria-live="polite" :class="{ 'has-error': saveError }">{{ draftState }}</span>
          </div>
          <div class="toolbar__actions">
            <el-button v-hasPermi="['gs:questionnaire:edit']" type="primary" :loading="saving" :disabled="!canEdit" @click="handleSave">保存草稿</el-button>
            <el-button v-hasPermi="['gs:questionnaire:edit']" :disabled="!canEdit" @click="handleTrial">试填</el-button>
            <el-button class="more-actions-toggle" :aria-expanded="moreActions" @click="moreActions = !moreActions">更多</el-button>
            <div class="toolbar__more" :class="{ 'is-open': moreActions }">
              <el-button v-hasPermi="['gs:questionnaire:publish']" :disabled="!canEdit" @click="handlePublish">发布</el-button>
              <el-button :icon="maximized ? 'CopyDocument' : 'FullScreen'" @click="maximized = !maximized">{{ maximized ? '恢复' : '最大化' }}</el-button>
            </div>
          </div>
        </div>
        <div class="designer-stats" :class="{ 'is-expanded': statsExpanded }" aria-live="polite">
          <div class="stats-secondary score-mode" v-if="detail">
            <label for="questionnaire-score-mode">计分方式</label>
            <el-select id="questionnaire-score-mode" :model-value="metadata.mode" :disabled="!canEdit" class="mode-select" @change="changeMode">
              <el-option v-for="option in SCORE_MODES" :key="option.value" :label="scoreModeLabel(option.value)" :value="option.value">
                {{ option.label }}
              </el-option>
            </el-select>
            <el-tooltip :content="metadata.mode === 'weighted' ? '将各题得分率按权重求平均' : '实得分合计 ÷ 满分合计 × 100'">
              <el-icon tabindex="0"><InfoFilled /></el-icon>
            </el-tooltip>
          </div>
          <span class="stats-secondary">{{ modules.length }} 个模块</span>
          <span><strong>{{ totals.questions }}</strong> 道题</span>
          <span class="stats-secondary">{{ totals.scored }} 道计分题</span>
          <el-tooltip content="只合计必答且分值大于 0 的题，包含隐藏题和可能跳过的题，不应用权重。选答题不计分。">
            <span tabindex="0">配置分值 <strong>{{ totals.points }}</strong> 分 <el-icon><InfoFilled /></el-icon></span>
          </el-tooltip>
          <span v-if="detail && effectiveTrialPassed" class="stats-secondary trial-status">
            <el-icon><CircleCheckFilled /></el-icon>草稿已试填
          </span>
          <el-tag v-else-if="detail" class="stats-secondary" size="small" type="warning">
            {{ trialPassed || detail.trialPassed || detail.latestVersionNo > 0 ? '草稿未试填 · 需重新试填' : '草稿未试填' }}
          </el-tag>
          <el-button class="stats-toggle" link type="primary" :aria-expanded="statsExpanded" @click="statsExpanded = !statsExpanded">{{ statsExpanded ? '收起' : '展开' }}</el-button>
          <div class="stats-secondary stats-impact">
            <PublishImpact
              v-if="alive && detail && !loadIssues.length && checkPermi(['gs:questionnaire:edit', 'gs:questionnaire:publish'])"
              :key="detail.questionnaireId"
              ref="impactRef"
              :questionnaire-id="detail.questionnaireId"
              :latest-version-no="detail.latestVersionNo"
              :dirty="isDirty()"
              @published="detail.latestVersionNo = $event"
              @error="showServerProblems('发布检查未通过', $event)"
            />
          </div>
        </div>
      </div>
      <el-alert v-if="saveError" type="error" show-icon :closable="false" class="mb-2" title="草稿未完整保存">
        {{ saveError }} 修改后会再次自动保存。
        <el-button v-hasPermi="['gs:questionnaire:edit']" link type="primary" :disabled="!canEdit" @click="handleSave">重试</el-button>
      </el-alert>
      <el-alert v-if="loadIssues.length" type="error" show-icon :closable="false" class="mb-2" title="草稿无法载入，为避免覆盖已有内容，已禁止保存">
        <div v-for="(m, i) in loadIssues" :key="i">{{ m }}</div>
      </el-alert>

      <div v-if="alive" ref="designerWrap" v-loading="loading || saving" class="designer-wrap" :class="`compact-${compactPane}`" :style="{ '--gs-selection-title': JSON.stringify(selectionTitle) }">
        <div class="compact-nav" aria-label="编辑器面板">
          <el-button class="compact-left-button" :aria-expanded="compactPane === 'left'" text type="primary" @click="toggleCompactPane('left')">{{ compactPane === 'left' ? '收起大纲' : '组件／大纲' }}</el-button>
          <el-button class="compact-right-button" :aria-expanded="compactPane === 'right'" text type="primary" @click="toggleCompactPane('right')">{{ compactPane === 'right' ? '收起配置' : '题目配置' }}</el-button>
        </div>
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
              <el-button v-if="designerRef?.hiddenLeft" class="reopen-left" link type="primary" @click="designerRef.hiddenLeft = false">组件／大纲</el-button>
              <span class="canvas-tools__label">编辑画布</span>
              <el-button link icon="Top" aria-label="上移题目" :disabled="!canMove(-1)" @click="moveQuestion(-1)" />
              <el-button link icon="Bottom" aria-label="下移题目" :disabled="!canMove(1)" @click="moveQuestion(1)" />
              <el-button link icon="CopyDocument" aria-label="复制题目" :disabled="!selectedItem" @click="useQuestionTool('copy')" />
              <el-button link title="删除当前题目" class="canvas-tools__delete" icon="Delete" aria-label="删除题目" :disabled="!selectedItem" @click="useQuestionTool('delete')" />
              <el-button v-if="designerRef?.hiddenRight" class="reopen-right" link type="primary" @click="designerRef.hiddenRight = false">题目配置</el-button>
            </div>
          </template>
        </FcDesigner>
        <Teleport v-if="outlineSearch && outlineTree && modules.length > 1" :to="outlineSearch">
          <el-button
            class="outline-toggle"
            link
            type="primary"
            :aria-label="outlineExpanded ? '收起全部模块' : '展开全部模块'"
            :title="outlineExpanded ? '收起全部模块' : '展开全部模块'"
            @click="toggleOutline"
          >{{ outlineExpanded ? '收起' : '展开' }}</el-button>
        </Teleport>
      </div>
    </template>

    <TrialPanel v-model="trialOpen" :questionnaire-id="questionnaireId" :contract="trialContract" @passed="trialPassed = true" />

    <el-dialog v-model="problems.visible" class="gs-designer-theme" :title="problems.title" width="min(620px, 96vw)" append-to-body>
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
import { shallowRef } from 'vue';
import { CircleCheckFilled } from '@element-plus/icons-vue';
import FcDesigner from '@form-create/vant-designer';
import { getQuestionnaire, saveQuestionnaireDraft, updateQuestionnaire } from '@/api/gs/questionnaire';
import { QuestionnaireDetail } from '@/api/gs/questionnaire/types';
import { checkPermi } from '@/utils/permission';
import { BRAND_TENANT_TIP_QUESTIONNAIRE, isDefaultTenant } from '../common/tenant';
import { SCORE_MODES, scoreModeLabel } from './status';
import { DESIGNER_PATH, PROJECT_LIST_PATH, QUESTIONNAIRE_LIST_PATH } from './designerPath';
import { ContractModule, ConvertError, contractToDesigner, findScriptMarkers, designerToContract, flattenQuestions, newField, isQuestionType, type AnyRule } from './schema/convert';
import { buildConfig, buildMenu, designerModules, fixCopiedFields, installDesigner, registerGsDragRules, unwrapDesignerRule } from './kit/designerConfig';
import { mountVantStyle, unmountVantStyle } from './kit/vantStyle';
import TrialPanel from './kit/TrialPanel.vue';
import PublishImpact from './PublishImpact.vue';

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
const designerWrap = ref<HTMLElement>();
const alive = ref(true);
const detail = ref<QuestionnaireDetail>();
const metadata = reactive({ name: '', mode: '' });
const maximized = ref(false);
const moreActions = ref(false);
const statsExpanded = ref(false);
const compactPane = ref<'left' | 'right' | ''>('');
const loadIssues = ref<string[]>([]);
const loading = ref(false);
const saving = ref(false);
const autoSaving = ref(false);
const saveError = ref('');
const savedAutomatically = ref(false);
const impactRef = ref<InstanceType<typeof PublishImpact>>();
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
const currentJson = computed(() => {
  try {
    return snapshot.value && designerRef.value ? designerRef.value.getJson() : '';
  } catch {
    return '';
  }
});
const structureDirty = computed(() => !!snapshot.value && currentJson.value !== snapshot.value);
const effectiveTrialPassed = computed(() => trialPassed.value && !modeDirty.value && !structureDirty.value);
const isDirty = () => nameDirty.value || modeDirty.value || structureDirty.value;
const draftState = computed(() => {
  if (saving.value || autoSaving.value) return '正在保存草稿…';
  if (saveError.value) return '保存失败';
  if (isDirty()) return '草稿待保存';
  return savedAutomatically.value ? '草稿已自动保存' : '已开启自动保存';
});

const modules = computed(() => designerModules(designerRef.value));
const liveQuestions = computed(() => modules.value.flatMap(({ children }) =>
  children.map(unwrapDesignerRule).filter(rule => isQuestionType(rule?.type))
));
const totals = computed(() => {
  const scores = liveQuestions.value.filter(rule => rule.gs?.required === true).map(rule => Number(rule.gs?.score) || 0).filter(score => score > 0);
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
const selectionTitle = computed(() => {
  const selected = designerRef.value?.activeRule;
  if (!selected) return '选择模块或题目';
  const group = modules.value.find(({ module, children }) => module === selected || children.some(item => unwrapDesignerRule(item) === selected));
  const title = String(selected.title || selected.props?.title || '未命名');
  return group && group.module !== selected ? `${group.module.title || group.module.props?.title || '模块'} / ${title}` : title;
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

// 复用 StructTree 的展开状态和拖动初始化。切换到组件时原树会卸载。
const outlineSearch = shallowRef<HTMLElement | null>(null);
type OutlineTree = {
  expandedKeys: Set<string>;
  viewTree: unknown[];
  applyCollapseAll(): void;
  applyExpandAll(nodes: unknown[]): void;
  queueInitSortable(): void;
};
const outlineTree = shallowRef<OutlineTree>();
const outlineExpanded = computed(() => !!outlineTree.value?.expandedKeys?.size);
const toggleOutline = () => {
  const tree = outlineTree.value;
  if (!tree) return;
  if (outlineExpanded.value) tree.applyCollapseAll();
  else tree.applyExpandAll(tree.viewTree);
  tree.queueInitSortable();
  outlineSearch.value?.closest('.el-main')?.scrollTo({ top: 0 });
};

// 根据实时规则装饰画布题名。第三方组件异步挂载节点时也补齐标记，不写入问卷结构。
const decorateQuestionTitles = () => {
  outlineSearch.value = designerWrap.value?.querySelector<HTMLElement>('._fd-struct-tree ._fd-tree__search') ?? null;
  const tree = designerRef.value?.$refs?.treeRef?.$refs?.tree;
  outlineTree.value = tree?.applyExpandAll && tree.applyCollapseAll && tree.queueInitSortable ? tree : undefined;
  const search = outlineSearch.value?.querySelector('input');
  search?.setAttribute('placeholder', '搜索模块或题目');
  search?.setAttribute('aria-label', '搜索模块或题目');
  // 大纲沿用原生节点和拖动菜单。只按规则 ID 补充模块总题数，筛选不改变数量。
  const counts = new Map(modules.value.map(({ module, children }) => [String(module.__fc__?.id), children.length]));
  designerWrap.value?.querySelectorAll<HTMLElement>('._fd-struct-tree ._fd-tree-node__content').forEach(node => {
    const label = node.querySelector<HTMLElement>('._fc-tree-label > span');
    if (!label) return;
    const title = label.textContent?.trim() ?? '';
    label.title = title;
    // 已有题号的导入题不再重复显示题型图标。始终保留原题名和搜索内容。
    label.toggleAttribute('data-numbered', /^第\s*\d+\s*题/.test(title));
    const count = counts.get(node.dataset.key ?? '');
    const menu = node.querySelector('.icon-more');
    menu?.setAttribute('aria-label', title + '的更多操作');
    if (count !== undefined) label.parentElement?.setAttribute('data-count', count + ' 题');
  });
  const entries = liveQuestions.value.map(rule => ({
    element: rule.__fc__?.parent?.exportEl?.$el as HTMLElement | undefined,
    required: rule.gs?.required === true,
    score: rule.gs?.required === true ? Number(rule.gs?.score) || 0 : 0
  }));
  for (const { element, required, score } of entries) {
    const title = element?.querySelector('.fc-form-title');
    title?.setAttribute('data-gs-meta', required ? `必答${score > 0 ? ` · ${score} 分` : ''}` : '选答');
  }
};
watchEffect(decorateQuestionTitles, { flush: 'post' });
watch(designerWrap, (element, _, onCleanup) => {
  if (!element) return;
  const observer = new MutationObserver(decorateQuestionTitles);
  observer.observe(element, { childList: true, subtree: true, characterData: true });
  decorateQuestionTitles();
  onCleanup(() => observer.disconnect());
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
  clearTimeout(saveTimer);
  saveError.value = '';
  savedAutomatically.value = false;
  compactPane.value = '';
  statsExpanded.value = false;
  moreActions.value = false;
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
    d.activeMenuTab = flattenQuestions(res.data.schema ?? []).length ? 'tree' : 'menu';
    loadedId = id;
    snapshot.value = d.getJson();
  } finally {
    if (seq === loadSequence) loading.value = false;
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

/** 两个接口分开记录已成功的部分，异步返回时只认发出请求时的那份内容。 */
const persistDraft = async (automatic: boolean): Promise<ContractModule[] | undefined> => {
  if (!designerRef.value || !detail.value || !loadedId) return;
  const id = loadedId;
  const seq = loadSequence;
  const d = designerRef.value;
  const needsDraft = structureDirty.value || (!automatic && !hasSavedSchema && !nameDirty.value && !modeDirty.value);
  const needsMetadata = nameDirty.value || modeDirty.value;
  const { name: questionnaireName, mode: scoreMode } = metadata;
  // 草稿保存已串行，网络失败后可以立刻重试相同内容。
  const options = { allowImmediateRetry: true };
  saveError.value = '';
  try {
    const contract = designerToContract(d.getRule());
    if (needsDraft) {
      const submittedJson = d.getJson();
      await saveQuestionnaireDraft(id, contract, automatic, options);
      if (seq !== loadSequence) return;
      hasSavedSchema = true;
      if (d.getJson() === submittedJson && fieldsOf(d.getRule()) !== fieldsOf(contract)) {
        d.setRule(contractToDesigner(contract));
        await nextTick();
        if (seq !== loadSequence) return;
        snapshot.value = d.getJson();
      } else {
        snapshot.value = submittedJson;
      }
      trialPassed.value = false;
    }
    if (needsMetadata) {
      await updateQuestionnaire({ questionnaireId: id, questionnaireName, scoreMode }, automatic, options);
      if (seq !== loadSequence || !detail.value) return;
      if (detail.value.scoreMode !== scoreMode) trialPassed.value = false;
      detail.value = { ...detail.value, questionnaireName, scoreMode };
    }
    if (needsDraft || needsMetadata) savedAutomatically.value = automatic;
    return contract;
  } catch (e) {
    if (seq !== loadSequence) return;
    saveError.value = e instanceof Error ? e.message.split(/\r?\n/)[0] : '保存失败，请检查网络或题目配置。';
    if (!automatic) showServerProblems('保存草稿失败', e);
  }
};

let saveTimer: ReturnType<typeof setTimeout> | undefined;
let pendingSave: Promise<ContractModule[] | undefined> | undefined;
const scheduleSave = () => {
  clearTimeout(saveTimer);
  if (!loadedId || !canEdit.value || !isDirty() || trialOpen.value || impactRef.value?.visible) return;
  saveTimer = setTimeout(async () => {
    if (!canEdit.value || !isDirty() || !loadedId || pendingSave || trialOpen.value || impactRef.value?.visible) return;
    autoSaving.value = true;
    pendingSave = persistDraft(true);
    try {
      await pendingSave;
    } finally {
      pendingSave = undefined;
      autoSaving.value = false;
      // 保存期间可继续输入，只有又发生了修改才继续保存。失败时等下一次编辑或手动重试。
      if (!saveError.value) scheduleSave();
    }
  }, 1500);
};
watch([currentJson, () => metadata.name, () => metadata.mode], () => {
  saveError.value = '';
  scheduleSave();
});
watch([trialOpen, () => impactRef.value?.visible], () => {
  if (!saveError.value) scheduleSave();
});

/** 手动保存、试填和发布先等正在进行的自动保存完成，再按最新画布一次性补齐差异。 */
const saveDraft = async () => {
  if (!canEdit.value || !loadedId) return;
  const seq = loadSequence;
  clearTimeout(saveTimer);
  saving.value = true;
  try {
    await pendingSave;
    if (seq !== loadSequence) return;
    const contract = await persistDraft(false);
    if (contract && !isDirty()) return contract;
  } finally {
    saving.value = false;
    if (!saveError.value) scheduleSave();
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
  if (await saveDraft()) impactRef.value?.confirm();
};

/** 复制、粘贴后把复制品的标识改成 q_/m_ 前缀的新标识 */
const afterCopy = () => {
  setTimeout(() => fixCopiedFields(designerRef.value), 30);
};

const projectReturn = computed(() => {
  const target = typeof route.query.projectReturn === 'string' ? router.resolve(route.query.projectReturn) : undefined;
  return target?.path === PROJECT_LIST_PATH && target.query.projectId === route.query.projectId ? target.fullPath : undefined;
});
const goBack = () => {
  const target = projectReturn.value || QUESTIONNAIRE_LIST_PATH;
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
  if (saving.value || impactRef.value?.publishing) {
    proxy?.$modal.msgWarning('正在保存或发布，请稍后再离开');
    return false;
  }
  await pendingSave;
  if (!isDirty()) return true;
  clearTimeout(saveTimer);
  try {
    await ElMessageBox.confirm('有未保存的修改，离开后会丢失，确认离开？', '提示', { type: 'warning' });
    return true;
  } catch {
    if (!saveError.value) scheduleSave();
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
  if (route.path === DESIGNER_PATH && (isDirty() || saving.value || autoSaving.value || impactRef.value?.publishing)) {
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
  clearTimeout(saveTimer);
  loadSequence++;
  alive.value = false;
  maximized.value = false;
  loadedId = '';
  unmountStyle();
  setTimeout(restoreGlobals, 0);
});
onBeforeUnmount(() => {
  clearTimeout(saveTimer);
  loadSequence++;
  window.removeEventListener('beforeunload', beforeUnload);
  unmountStyle();
  restoreGlobals();
});
</script>

<style>
/* 以下样式作用于设计器画布里的自定义组件，类名都带 gs- 前缀 */
.gs-module {
  border: 1px solid var(--el-border-color-light);
  border-radius: var(--radius-sm);
  margin: var(--space-1) 0;
  background: var(--surface-container-lowest);
}
.gs-module__title {
  padding: var(--space-2) var(--space-3);
  font-weight: 600;
  font-size: var(--fs-section);
  line-height: var(--lh-section);
  color: var(--text-primary);
  background: var(--surface);
  overflow-wrap: anywhere;
  border-bottom: 1px solid var(--el-border-color-light);
}
.gs-module__body { min-height: var(--row-min-height-double); padding: var(--space-2); }
.gs-attachment {
  border: 1px dashed var(--el-border-color);
  border-radius: var(--radius-sm);
  padding: var(--space-2);
  text-align: center;
  font-size: var(--fs-body);
  color: var(--el-text-color-secondary);
}
.gs-attachment__kind { font-size: var(--fs-body); color: var(--el-text-color-regular); margin-bottom: var(--space-1); }
</style>

<style scoped>
:global(.app-main:has(> .gs-designer-page)) { padding: var(--space-2); }
.gs-designer-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  height: 100%;
  padding: 0;
  min-width: 0;
  background: var(--surface);
  font-size: var(--fs-body);
  color: var(--text-primary);
}
.gs-designer-page.is-maximized {
  position: fixed;
  inset: 0;
  z-index: 1900;
  height: 100dvh;
  padding: var(--space-2);
  overflow: auto;
}
.toolbar-card {
  flex: none;
  background: var(--surface-container-lowest);
  border: 1px solid var(--el-border-color-light);
  border-radius: var(--radius-sm);
  overflow: hidden;
}
.toolbar { display: flex; align-items: center; gap: var(--space-2); flex-wrap: wrap; padding: var(--space-2) var(--space-3); }
.toolbar__title { display: flex; align-items: center; gap: var(--space-2); flex: 1 1 auto; min-width: 0; flex-wrap: wrap; }
.toolbar__title h1 { margin: 0; font-size: var(--fs-page-title); line-height: var(--lh-page-title); font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 100%; }
.toolbar__title > :not(h1) { flex-shrink: 0; }
.toolbar :deep(.el-tag) { font-size: var(--fs-meta); }
.toolbar__actions, .toolbar__more { display: flex; align-items: center; gap: var(--space-2); flex-wrap: wrap; }
.toolbar__actions :deep(.el-button + .el-button) { margin-left: 0; }
.draft-state { color: var(--text-muted); font-size: var(--fs-meta); }
.draft-state.has-error { color: var(--el-color-danger); }
.designer-stats { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2) var(--space-4); padding: var(--space-1) var(--space-3); border-top: 1px solid var(--el-border-color-lighter); font-size: var(--fs-meta); line-height: var(--lh-meta); color: var(--text-secondary); }
.designer-stats strong { color: var(--color-primary); font-size: var(--fs-body); }
.designer-stats .el-icon { vertical-align: middle; }
.trial-status { display: inline-flex; gap: var(--space-1); align-items: center; }
.trial-status .el-icon { color: var(--el-color-success); font-size: var(--fs-section); }
.stats-impact { min-width: 0; }
.stats-impact:empty { display: none; }
.score-mode { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-2); }
.mode-select { width: 106px; }
.more-actions-toggle, .stats-toggle { display: none; }
.designer-wrap {
  position: relative;
  flex: 1 1 0;
  display: flex;
  flex-direction: column;
  min-height: 200px;
  min-width: 0;
  overflow: hidden;
  container-type: inline-size;
}
.designer-wrap :deep(._fc-designer) { min-height: 0; flex: 1 1 0 !important; height: auto !important; background: var(--surface); --fc-tool-border-color: var(--color-primary); }
.designer-wrap :deep(._fc-designer > .el-main) { min-height: 0; overflow: hidden; }
.designer-wrap :deep(._fc-designer > .el-main > .el-container) { min-width: 0; position: relative; gap: var(--space-3); }
.designer-wrap :deep(:is(._fc-l, ._fc-m, ._fc-r)) { min-width: 0; min-height: 0; border: 1px solid var(--el-border-color-light); border-radius: var(--radius-sm); background: var(--surface-container-lowest); }
.designer-wrap :deep(._fc-l > .el-container > .el-main), .designer-wrap :deep(._fc-r > .el-container > .el-main) { min-height: 0; overflow: auto; padding: var(--space-2); }
.designer-wrap :deep(._fc-m-con) { padding: var(--space-2); min-height: 0; min-width: 0; background: var(--surface); overflow: auto; }
.designer-wrap :deep(._fc-m-con > a) { display: none; }
.designer-wrap :deep(._fc-m-drag.mobile) {
  --van-cell-font-size: 16px;
  --van-primary-color: var(--color-primary);
  width: 100%;
  border: 1px solid var(--el-border-color-light);
  border-radius: var(--radius-sm);
  background: var(--surface-container-lowest);
}
.designer-wrap :deep(._fc-m-tools) { height: auto; min-height: var(--control-height-lg); padding: var(--space-1) var(--space-2); flex-wrap: wrap; gap: var(--space-1); }
.designer-wrap :deep(._fc-m-tools-r) { flex-wrap: wrap; min-width: 0; gap: var(--space-1); }
.canvas-tools { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-1); color: var(--text-secondary); }
.canvas-tools :deep(.el-button + .el-button) { margin-left: 0; }
.canvas-tools__delete { border-inline-start: 1px solid var(--el-border-color); padding-inline-start: var(--space-2); }
/* 保留删除与清空的两个确认入口，危险色仅在交互时强化。 */
.designer-wrap :deep(._fc-m-tools-r > .el-button--danger) {
  margin: 0;
  background: transparent;
  border-color: var(--el-border-color);
  color: var(--text-secondary);
  font-size: var(--fs-meta);
  height: var(--control-height-sm);
}
.designer-wrap :deep(._fc-m-tools-r > .el-button--danger .icon-delete) { display: none; }
.designer-wrap :deep(._fc-m-tools-r > .el-button--danger:is(:hover, :focus-visible)),
.canvas-tools__delete:not(:disabled):is(:hover, :focus-visible) {
  background: var(--el-color-danger-light-9);
  border-color: var(--el-color-danger-light-5);
  color: var(--el-color-danger-dark-2);
}
/* 覆盖拖拽容器的 break-all，保留短英文和括号，超长单词才在行内拆分。 */
.designer-wrap :deep(.gs-module__body .fc-form-title) { word-break: normal; overflow-wrap: anywhere; color: var(--text-primary); font-weight: 500; }
.designer-wrap :deep(.fc-form-title[data-gs-meta]::after) {
  content: attr(data-gs-meta);
  margin-inline-start: var(--space-2);
  padding-inline: var(--space-1);
  border-radius: var(--radius-sm);
  font-size: var(--fs-meta);
  background: var(--color-primary-soft);
  color: var(--color-primary);
  white-space: nowrap;
}
.designer-wrap :deep(._fd-drag-tool) { outline-color: transparent; }
.designer-wrap :deep(._fd-drag-tool:hover) { outline-color: var(--el-border-color); }
.designer-wrap :deep(._fd-drag-tool.active) { outline: 1px solid var(--color-primary); }
.designer-wrap :deep(._fd-drag-tool.active > .gs-module > .gs-module__title),
.designer-wrap :deep(.gs-module__body ._fd-drag-tool.active .van-field__label) { background: var(--color-primary-soft); }
.designer-wrap :deep(._fd-drag-btn:not(._fd-drag-danger)) { background: var(--color-primary); color: var(--color-on-primary); }
.designer-wrap :deep(._fd-drag-danger) { background: var(--el-color-danger-light-9); color: var(--el-color-danger-dark-2); margin-inline-start: var(--space-1); }
.designer-wrap :deep(._fd-drag-danger:hover) { background: var(--el-color-danger); color: var(--el-color-white); }
.designer-wrap :deep(.gs-module__body ._fd-drag-tool.active) { padding-top: var(--control-height-sm); }
.designer-wrap :deep(.gs-module__body ._fd-drag-tool.active > ._fd-drag-r) { top: 0; bottom: auto; }
.designer-wrap :deep(.gs-module__body .van-field__control--right) { text-align: left; justify-content: flex-start; }
.designer-wrap :deep(.gs-module__body .van-field__control--right :is(.van-radio-group, .van-checkbox-group)) { justify-content: flex-start; }
.designer-wrap :deep(.gs-module__body .van-field__control--right > .gs-attachment) { width: 100%; }
.designer-wrap :deep(._fc-m-drag ._fd-draggable-drag) { padding: var(--space-1) var(--space-1) var(--space-5); }
/* 去掉后台全局 aside 留白，让配置列按扣除滚动条后的实际宽度布局。 */
.designer-wrap :deep(.el-aside) { padding: 0; margin-bottom: 0; }
/* 三栏从 1088px 起按富余宽度为长题干和配置留白，始终给画布至少 480px。 */
.designer-wrap :deep(._fc-l) { --el-aside-width: 232px !important; }
.designer-wrap :deep(._fc-r) { --el-aside-width: 352px !important; --el-color-primary: var(--color-primary); }
@container (width >= 1088px) {
  .designer-wrap :deep(._fc-l) { --el-aside-width: min(296px, calc(232px + (100cqw - 1088px) * .25)) !important; }
  .designer-wrap :deep(._fc-r) { --el-aside-width: min(384px, calc(352px + (100cqw - 1088px) * .125)) !important; }
}
.designer-wrap :deep(._fc-l-group) { border: 0; margin: 0; }
.designer-wrap :deep(._fc-l-title) { padding: var(--space-2) 0; }
.designer-wrap :deep(._fc-l-group ._fc-l-list) { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.designer-wrap :deep(._fc-l-item) { border: 1px solid var(--el-border-color-light); border-radius: var(--radius-sm); margin: var(--space-1); padding: var(--space-2) var(--space-1); background: var(--surface-container-lowest); color: var(--text-primary); }
.designer-wrap :deep(._fc-l-item ._fc-l-icon) { padding: 0 0 var(--space-1); }
.designer-wrap :deep(._fc-l-item:hover) { background: var(--color-primary-soft); color: var(--color-primary); border-color: var(--color-primary); }
/* buildMenu 将模块固定在首位。保留设计器原有的点击和拖拽区域。 */
.designer-wrap :deep(._fc-l-list > ._fc-l-item:first-child) {
  grid-column: 1 / -1;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  margin: var(--space-1);
  padding: var(--space-2) var(--space-1);
  border: 1px solid var(--el-color-primary-light-5);
  border-radius: var(--radius-sm);
  background: var(--color-primary-soft);
  color: var(--color-primary);
  font-weight: 600;
}
.designer-wrap :deep(._fc-l-list > ._fc-l-item:first-child ._fc-l-icon) { padding: 0; }
.designer-wrap :deep(._fc-l-list > ._fc-l-item:first-child:hover) {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-8);
}
.designer-wrap :deep(._fc-r-config) { grid-template-columns: minmax(0, 1fr); }
.designer-wrap :deep(:is(._fc-l-tab, ._fc-l-title, ._fc-r-tab, .el-divider__text)) { font-size: var(--fs-body); color: var(--text-primary); }
.designer-wrap :deep(:is(._fc-l-tab.active, ._fc-r-tab.active)) { color: var(--color-primary); border-color: var(--color-primary); }
.designer-wrap :deep(:is(._fc-l-name, ._fd-tree-node__label)) { font-size: var(--fs-body); }
/* 大纲保留原生展开、筛选、拖放和更多操作。减少树的双重缩进，给题干留两行。 */
.designer-wrap :deep(._fd-struct-tree) { padding: 0; }
.designer-wrap :deep(._fd-tree__search) {
  display: flex;
  align-items: baseline;
  gap: var(--space-2);
  position: sticky;
  top: calc(-1 * var(--space-2));
  z-index: 2;
  background: var(--surface-container-lowest);
  padding-top: var(--space-1);
}
.outline-toggle.el-button { flex: none; box-shadow: none; font-size: var(--fs-meta); min-height: var(--control-height-md); }
.designer-wrap :deep(._fd-tree__search ._fc-search-input) { flex: 1; min-width: 0; font-size: var(--fs-meta); }
.designer-wrap :deep(._fd-tree-node__children) { margin-left: 0 !important; }
.designer-wrap :deep(._fd-tree-node__content) {
  border-radius: var(--radius-sm);
  padding-left: var(--space-2) !important;
  color: var(--text-secondary);
}
.designer-wrap :deep(._fd-tree__list > li > ._fd-tree-node__content) {
  margin-block: var(--space-1);
  background: var(--surface);
  color: var(--text-primary);
  font-weight: 600;
}
.designer-wrap :deep(._fd-tree-node__expand) { width: var(--control-height-sm); height: var(--control-height-md); color: inherit; }
.designer-wrap :deep(._fd-tree-node__expand.is-leaf),
.designer-wrap :deep(._fc-tree-label:has([data-numbered]) > i),
.designer-wrap :deep(._fc-tree-label > .icon-group) { display: none; }
.designer-wrap :deep(._fc-tree-node) { height: auto; min-height: var(--row-min-height); padding: var(--space-1); line-height: var(--lh-meta); }
.designer-wrap :deep(._fc-tree-label) { flex: 1; gap: var(--space-2); }
.designer-wrap :deep(._fc-tree-label > i) { margin: 0; font-size: var(--fs-body); color: var(--text-muted); }
.designer-wrap :deep(._fc-tree-label > span) {
  white-space: normal;
  overflow-wrap: anywhere;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
.designer-wrap :deep(._fc-tree-label[data-count]::after) {
  content: attr(data-count);
  margin-left: auto;
  flex: none;
  color: var(--text-secondary);
  font-weight: 400;
  font-size: var(--fs-meta);
}
.designer-wrap :deep(._fc-tree-more) { flex: none; justify-content: center; width: var(--control-height-sm); padding: 0; }
.designer-wrap :deep(._fc-tree-more .icon-more) { color: var(--text-muted); line-height: var(--control-height-md); text-align: center; width: var(--control-height-sm); }
@media (hover: hover) and (pointer: fine) {
  .designer-wrap :deep(._fc-tree-node:not(.active, :hover, :focus-within, :has([aria-expanded="true"])) ._fc-tree-more) { opacity: 0; }
}
.designer-wrap :deep(._fd-struct-tree ._fd-tree-node__content:is(:hover, .is-drop-inner, :has(._fc-tree-node.active))) {
  color: var(--color-primary) !important;
  background: var(--color-primary-soft);
}
.designer-wrap :deep(._fd-tree-node__content:has(._fc-tree-node.active)) { box-shadow: inset var(--space-1) 0 var(--color-primary); }
.designer-wrap :deep(._fc-tree-node.active) { color: var(--color-primary); font-weight: 600; }
.designer-wrap :deep(._fc-tree-node:is(:hover, .active) i) { color: var(--color-primary); }
.designer-wrap :deep(._fd-struct-tree :is(._fd-tree-node__drop-line, ._fd-tree__drop-line)) { background: var(--color-primary); }
.designer-wrap :deep(._fd-tree__list:not(:has(> li))::before) { content: '暂无匹配的模块或题目'; color: var(--text-muted); font-size: var(--fs-meta); }

/* 右栏只有一个配置页。标题和当前对象共用一行，题型与隐藏开关共用一行。 */
.designer-wrap :deep(._fc-r ._fc-r-tabs) {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding-inline: var(--space-4);
  border-color: var(--el-border-color-light);
}
.designer-wrap :deep(._fc-r ._fc-r-tab), .designer-wrap :deep(._fc-r ._fc-r-tab.active) { flex: none; color: var(--text-primary); border: 0; }
.designer-wrap :deep(._fc-r-tabs::after) {
  content: var(--gs-selection-title);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--fs-meta);
  color: var(--text-secondary);
}
.designer-wrap :deep(._fc-r > .el-container > ._fc-r-tab-props) { padding: var(--space-4); }
.designer-wrap :deep(._fc-r-tab-props > ._fc-r-title) { display: none; }
.designer-wrap :deep(._fc-r-tab-props > ._fd-type-select) { display: inline-flex; vertical-align: middle; }
.designer-wrap :deep(._fd-type-select .el-tag) {
  background: var(--color-primary-soft);
  color: var(--color-primary);
  border: 0;
  border-radius: var(--radius-sm);
  font-size: var(--fs-meta);
  font-weight: 500;
}
.designer-wrap :deep(._fc-r-tab-props > ._fd-config-item) { display: inline-flex; width: auto; vertical-align: middle; margin: 0 0 0 var(--space-4); }
.designer-wrap :deep(._fc-r-tab-props > ._fd-config-item ._fd-ci-head) { gap: var(--space-2); }
.designer-wrap :deep(._fc-r-tab-props > ._fd-config-item ._fd-ci-con) { min-width: 0; width: auto; }
.designer-wrap :deep(._fc-r-tools-close) { top: var(--space-4); right: var(--space-4); }
.designer-wrap :deep(._fc-r-config) { margin-top: var(--space-3); }
.designer-wrap :deep(._fc-r-config > div > .el-divider) { display: none; }
.designer-wrap :deep(._fc-r-tab-props .el-form-item) { margin-bottom: var(--space-4) !important; }
.designer-wrap :deep(._fc-r .el-form-item:has(.gs-cfg, .gs-opts) > .el-form-item__label) {
  position: absolute;
  clip-path: inset(50%);
  height: 1px;
  overflow: hidden;
}
.designer-wrap :deep(._fc-r .el-form-item:has(._fd-field-input)) { display: flex; flex-direction: row; align-items: center; gap: var(--space-2); }
.designer-wrap :deep(._fc-r .el-form-item:has(._fd-field-input) > .el-form-item__label) { margin: 0; width: auto !important; padding: 0; color: var(--text-secondary); font-weight: 400; font-size: var(--fs-meta); }
.designer-wrap :deep(._fc-r .el-form-item:has(._fd-field-input) > .el-form-item__content) { flex: 1; min-width: 0; }
.designer-wrap :deep(._fd-field-input .el-input__wrapper) { box-shadow: none; background: var(--surface); }
.designer-wrap :deep(._fd-field-input .el-input__inner) { -webkit-text-fill-color: var(--text-secondary); font-size: var(--fs-meta); }
.designer-wrap :deep(._fc-r :is(.gs-cfg, .gs-opts)) { width: 100%; min-width: 0; font-size: var(--fs-body); }
.designer-wrap :deep(._fc-r :is(._fd-ci-label, .el-form-item__label)) { font-size: var(--fs-body); color: var(--text-primary); }
.designer-wrap :deep(._fc-r :is(.el-input, .el-textarea, .el-select__wrapper, .el-checkbox__label, .el-button)) { font-size: var(--fs-body); }
.designer-wrap :deep(._fc-r .el-textarea__inner) { padding: var(--space-2) var(--space-3) var(--lh-meta); line-height: var(--lh-body); }
.compact-nav { display: none; flex: none; align-items: center; gap: var(--space-2); background: var(--surface-container-lowest); }
.compact-nav :deep(.el-button + .el-button) { margin-left: 0; }
.compact-nav .compact-right-button { display: none; }
@container (width < 1088px) {
  .compact-nav { display: flex; }
  .canvas-tools .reopen-left { display: none; }
  .designer-wrap :deep(._fc-l) {
    position: absolute;
    inset-block: 0;
    left: 0;
    width: min(296px, 88%);
    z-index: 5;
    box-shadow: var(--elev-2);
  }
  .designer-wrap:not(.compact-left) :deep(._fc-l), .designer-wrap :deep(._fc-l-open) { display: none; }
  .designer-wrap :deep(._fc-l-close) { display: none; }
}
@container (width < 844px) {
  .compact-nav .compact-right-button { display: inline-flex; }
  .canvas-tools .reopen-right { display: none; }
  .designer-wrap :deep(._fc-r) { position: absolute; inset-block: 0; right: 0; width: min(var(--el-aside-width), 100%); z-index: 5; box-shadow: var(--elev-2); }
  .designer-wrap:not(.compact-right) :deep(._fc-r), .designer-wrap :deep(._fc-r-open) { display: none; }
  .designer-wrap.compact-left :deep(._fc-r), .designer-wrap.compact-right :deep(._fc-l) { display: none; }
  .designer-wrap :deep(._fc-l-close), .designer-wrap :deep(._fc-r-close) { display: none; }
}
@media (max-height: 599px), (max-width: 767px) {
  .designer-stats:not(.is-expanded) .stats-secondary { display: none; }
  .stats-toggle { display: inline-flex; }
  .toolbar__more { display: none; }
  .toolbar__more.is-open { display: flex; }
  .more-actions-toggle { display: inline-flex; }
  .designer-wrap { min-height: 200px; }
}
@media (max-width: 767px) {
  .toolbar { padding: var(--space-2); gap: var(--space-1); }
  .toolbar__title { flex: 1 1 100%; }
  .toolbar__title h1 { font-size: var(--fs-section); line-height: var(--lh-section); }
  .toolbar__actions { flex: 1 1 100%; }
  .designer-stats { padding-inline: var(--space-2); gap: var(--space-2); }
  .canvas-tools__label { display: none; }
  .compact-nav :deep(.el-button), .toolbar__actions :deep(.el-button) { min-height: var(--touch-min); }
  .canvas-tools :deep(.el-button) { min-width: var(--control-height-lg); min-height: var(--control-height-md); }
}
@media (max-height: 599px) {
  .toolbar { padding-block: var(--space-1); }
  .toolbar__title { flex: 1 1 0; }
  .toolbar__title h1 { font-size: var(--fs-section); line-height: var(--lh-section); }
  .designer-stats { padding-block: 0; }
  .designer-wrap :deep(._fd-tree__search) { padding-top: 0; }
  .designer-wrap :deep(._fd-tree__search .el-input__wrapper) { margin-bottom: var(--space-1); }
  .designer-wrap :deep(._fc-tree-node) { min-height: var(--control-height-md); }
  .designer-wrap :deep(._fc-r > .el-container > ._fc-r-tab-props) { padding-block: var(--space-2); }
  .designer-wrap :deep(._fc-r-tools-close) { top: var(--space-2); }
  .designer-wrap :deep(._fc-r-config) { margin-top: var(--space-1); }
}
.problem-list { margin: 0; padding-left: var(--space-5); line-height: var(--lh-body); max-height: 60vh; overflow: auto; }
</style>
