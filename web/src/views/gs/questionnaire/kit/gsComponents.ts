import { defineComponent, h } from 'vue';
import { ATTACHMENT_TYPE, KIND_LABELS, Kind, MODULE_TYPE, defaultGs, newField } from '../schema/convert';

/** 设计器画布里的“模块”容器：标题加一块放题目的区域 */
export const GsModuleView = defineComponent({
  name: 'GsModuleView',
  props: { title: { type: String, default: '' } },
  setup(props, { slots }) {
    return () =>
      h('div', { class: 'gs-module' }, [
        h('div', { class: 'gs-module__title' }, props.title || '未命名模块'),
        h('div', { class: 'gs-module__body' }, slots.default?.())
      ]);
  }
});

/** 设计器画布里的“附件题”占位：只显示题型、格式，上传组件在 B9 */
export const GsAttachmentView = defineComponent({
  name: 'GsAttachmentView',
  props: {
    kind: { type: String, default: 'image' },
    formats: { type: String, default: '' },
    modelValue: { type: null, default: undefined }
  },
  setup(props) {
    return () =>
      h('div', { class: 'gs-attachment' }, [
        h('div', { class: 'gs-attachment__kind' }, `附件题：${KIND_LABELS[props.kind as Kind] ?? props.kind}`),
        h('div', { class: 'gs-attachment__tip' }, props.formats ? `允许格式：${props.formats}` : '未限制格式') ,
        h('div', { class: 'gs-attachment__tip' }, '上传在填写端实现，这里只做占位')
      ]);
  }
});

/** 可放进模块的题目组件（与后端类型白名单一致，去掉模块本身） */
export const QUESTION_ITEMS = [
  { name: 'radio', label: '单选框', icon: 'icon-radio' },
  { name: 'checkbox', label: '多选框', icon: 'icon-checkbox' },
  { name: 'input', label: '输入框', icon: 'icon-input' },
  { name: 'textarea', label: '多行输入框', icon: 'icon-textarea' },
  { name: 'stepper', label: '数字输入框', icon: 'icon-number' },
  { name: 'rate', label: '评分', icon: 'icon-rate' },
  { name: 'slider', label: '滑块', icon: 'icon-slider' },
  { name: 'datePicker', label: '日期', icon: 'icon-date' },
  { name: 'timePicker', label: '时间', icon: 'icon-time' },
  { name: ATTACHMENT_TYPE, label: '附件', icon: 'icon-upload' }
];

export const QUESTION_NAMES = QUESTION_ITEMS.map((i) => i.name);

/** 自定义组件的拖拽规则（设计器 DragRule）。属性面板由 GsConfig 提供 */
export const gsModuleDragRule = {
  name: MODULE_TYPE,
  label: '模块',
  icon: 'icon-group',
  drag: true,
  inside: false,
  mask: false,
  handleBtn: ['copy', 'delete'],
  allowDrag: { item: QUESTION_NAMES },
  languageKey: [],
  rule() {
    return {
      type: MODULE_TYPE,
      field: newField('m'),
      title: '新模块',
      input: false,
      wrap: { show: false },
      native: false,
      col: { show: true },
      props: { title: '新模块' },
      children: []
    };
  },
  loadRule(rule: Record<string, any>) {
    rule.input = false;
    rule.wrap = { show: false };
    rule.native = false;
    rule.col = { show: true };
    rule.props = { ...(rule.props ?? {}), title: rule.props?.title ?? rule.title ?? '' };
  },
  props() {
    return [{ type: 'input', field: 'title', title: '模块名称', props: { maxlength: 200, showWordLimit: true } }];
  }
};

export const gsAttachmentDragRule = {
  name: ATTACHMENT_TYPE,
  label: '附件',
  icon: 'icon-upload',
  input: true,
  mask: true,
  languageKey: [],
  rule() {
    return {
      type: ATTACHMENT_TYPE,
      field: newField('q'),
      title: '附件题',
      info: '',
      props: { kind: 'image', formats: '' },
      gs: defaultGs(ATTACHMENT_TYPE)
    };
  },
  props() {
    return [{ type: 'GsConfig', field: 'formCreateGs', title: '计分与显示', props: { ruleType: ATTACHMENT_TYPE } }];
  }
};
