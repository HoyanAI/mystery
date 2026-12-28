import type { App } from 'vue';
import elmFormCreate from '@form-create/element-ui';
import FcDesigner from '@form-create/vant-designer';
import vant from 'vant';
import { registerElementComponents } from './elementComponents';
import {
  ALLOWED_TYPES,
  ATTACHMENT_TYPE,
  MODULE_TYPE,
  defaultGs,
  defaultOptions,
  isQuestionType,
  newField,
  type AnyRule
} from '../schema/convert';
import { GsAttachmentView, GsModuleView, QUESTION_ITEMS, gsAttachmentDragRule, gsModuleDragRule } from './gsComponents';
import GsConfig from './GsConfig.vue';
import GsOptionsEditor from './GsOptionsEditor.vue';

let registered = false;

/**
 * 只在设计器页面调用：把设计器需要的 Element Plus、Vant 与自研组件挂到应用上。
 * 这些包只被设计器页面引用，构建时进独立分包，不影响其他页面。
 */
export const installDesigner = (app: App) => {
  if (registered) return;
  registered = true;
  registerElementComponents(app);
  app.use(vant);
  // 属性面板用的是 element-ui 版的 form-create，自研配置组件要注册在它上面
  elmFormCreate.component('GsConfig', GsConfig as any);
  elmFormCreate.component('GsOptionsEditor', GsOptionsEditor as any);
  // 画布里渲染用的组件
  (FcDesigner as any).component(MODULE_TYPE, GsModuleView);
  (FcDesigner as any).component(ATTACHMENT_TYPE, GsAttachmentView);
};

/** 注册自定义组件的拖拽规则，并让题目组件只能放进模块（设计器挂载后调用） */
export const registerGsDragRules = (designer: any, onMissingModule: () => void) => {
  if (designer.dragRuleList?.[MODULE_TYPE]) return;
  designer.addComponent([gsModuleDragRule, gsAttachmentDragRule]);
  const list = designer.dragRuleList ?? {};
  QUESTION_ITEMS.forEach((item) => {
    if (list[item.name]) list[item.name].allowDragTo = [MODULE_TYPE];
  });
  const originalClick = designer.clickMenu;
  // 库默认只向根添加。把问卷组件的点击交给同一个内部拖拽插入入口，
  // 保留配置、撤销历史和自动选中，拖放本身仍由设计器处理。
  designer.clickMenu = (menu: { name: string }) => {
    if (menu.name === MODULE_TYPE) return originalClick.call(designer, menu);
    const modules = designerModules(designer);
    const selected = designer.activeRule;
    const group = modules.find(({ module, children }) => module === selected || children.some((item) => unwrapDesignerRule(item) === selected))
      ?? modules.at(-1);
    if (!group) return onMissingModule();
    const previous = group.children.findIndex((item) => unwrapDesignerRule(item) === selected);
    designer.dragMenu({ menu, children: group.children, index: previous < 0 ? group.children.length : previous + 1 });
  };
};

export const unwrapDesignerRule = (item: AnyRule): AnyRule => item.type === 'DragTool' ? item.children[0] : item;

export const designerModules = (designer: any): Array<{ module: AnyRule; children: AnyRule[] }> =>
  (designer?.children ?? []).flatMap((item: AnyRule) => {
    const module = unwrapDesignerRule(item);
    return module?.type === MODULE_TYPE ? [{ module, children: module.children[0]?.children ?? [] }] : [];
  });

/** 左侧组件栏：只保留问卷用到的组件，与后端类型白名单一致 */
export const buildMenu = () => [
  {
    name: 'gs',
    title: '问卷组件',
    list: [
      { name: MODULE_TYPE, label: gsModuleDragRule.label, icon: gsModuleDragRule.icon },
      ...QUESTION_ITEMS.map((i) => ({ ...i, allowDragTo: [MODULE_TYPE] }))
    ]
  }
];

const gsConfigRule = (type: string) => ({ type: 'GsConfig', field: 'formCreateGs', title: '计分与显示', props: { ruleType: type } });
const optionsRule = () => ({ type: 'GsOptionsEditor', field: 'formCreateOptions', title: '选项（文字与分值）' });
const placeholderRule = () => ({ type: 'input', field: 'placeholder', title: '占位提示' });

const initQuestion = (type: string) => (rule: Record<string, any>) => {
  rule.field = newField('q');
  rule.gs = defaultGs(type);
  if (type === 'textarea') rule.type = 'textarea';
  if (type === 'slider') rule.props = { ...rule.props, min: 0, max: rule.gs.maxRating, step: 1 };
  delete rule.effect;
  if (type === 'radio' || type === 'checkbox') {
    rule.optionsTo = 'props.options';
    rule.options = defaultOptions();
  }
};

/** 设计器配置：裁掉事件、联动、脚本、样式等入口，属性面板换成问卷自己的 */
export const buildConfig = (): any => {
  const componentRule: Record<string, any> = {};
  ['radio', 'checkbox'].forEach((t) => (componentRule[t] = () => [optionsRule(), gsConfigRule(t)]));
  ['input', 'textarea'].forEach((t) => (componentRule[t] = () => [placeholderRule(), gsConfigRule(t)]));
  ['stepper', 'rate', 'slider', 'datePicker', 'timePicker'].forEach((t) => (componentRule[t] = () => [gsConfigRule(t)]));

  const updateDefaultRule: Record<string, any> = {};
  QUESTION_ITEMS.forEach((i) => {
    if (i.name !== ATTACHMENT_TYPE) updateDefaultRule[i.name] = initQuestion(i.name);
  });

  return {
    device: 'mobile',
    // 题名独占一行，避免在手机画布里和控件争用宽度。
    formOptions: { form: { labelAlign: 'top' } },
    // 入口裁剪（05 方案第 6 节第 11 项）
    showDevice: false,
    showMenuBar: false,
    showAi: false,
    showLanguage: false,
    showJsonPreview: false,
    showInputData: false,
    showSaveBtn: false,
    showPreviewBtn: false,
    showFormConfig: false,
    showControl: false,
    showEventForm: false,
    showValidateForm: false,
    showStyleForm: false,
    showCustomProps: false,
    showComponentName: false,
    exitConfirm: false,
    switchType: false,
    // 标识不可编辑；复制时由设计器先换成随机标识，再由页面改成 q_/m_ 前缀
    fieldReadonly: true,
    nameReadonly: true,
    autoResetField: true,
    autoResetName: true,
    hiddenMenu: ['main', 'subform', 'aide', 'layout'].filter((n) => n !== 'gs'),
    // 先编辑题目文字，保留标识的只读入口。
    baseRule: {
      rule: () => [
        {
          type: 'input',
          field: 'title',
          value: '',
          title: '题目文字',
          props: { type: 'textarea', maxlength: 2000, showWordLimit: true, autosize: { minRows: 1, maxRows: 4 } }
        },
        { type: 'FieldInput', field: 'field', value: '', title: '标识（自动生成，不可修改）' }
      ]
    },
    componentRule,
    updateDefaultRule,
    allowDrag: { [MODULE_TYPE]: { item: QUESTION_ITEMS.map((i) => i.name) } }
  };
};

/**
 * 复制题目、粘贴后：设计器给复制品换的是随机标识（没有 q_/m_ 前缀），这里改成合规的新标识，
 * 并去掉复制品上的跳转（目标未必在它之后）。直接改设计器里的活规则。
 */
export const fixCopiedFields = (designer: any) => {
  const all: any[] = designer?.dragForm?.api?.all?.() ?? [];
  const live = all.filter((r) => r && typeof r.type === 'string' && ALLOWED_TYPES.includes(r.type) && typeof r.field === 'string');
  const used = new Set<string>(live.map((r) => r.field));
  const seen = new Set<string>();
  live.forEach((r) => {
    const isModule = r.type === MODULE_TYPE;
    const prefix = isModule ? 'm_' : 'q_';
    if (r.field.startsWith(prefix) && !seen.has(r.field)) {
      seen.add(r.field);
      return;
    }
    const nf = newField(isModule ? 'm' : 'q', used);
    used.add(nf);
    seen.add(nf);
    r.field = nf;
    if (!isModule && isQuestionType(r.type) && r.gs?.jumps) {
      const { jumps: _jumps, ...rest } = r.gs;
      r.gs = rest;
    }
  });
};
