/**
 * 设计器与 form-create 的模板按名字解析 el-* 组件，需要全局注册。
 * 这里用 element-plus 的“组件目录”深层导入，而不是 `from 'element-plus'`：
 * 后者的总入口被 main.ts 等引用，会让全部组件进入主包；深层导入只让设计器独有的组件进设计器分包。
 * 也不用 app.use(ElementPlus)：它会重置应用级的全局配置（语言、尺寸等）。
 */
import type { App } from 'vue';
import { ElAlert } from 'element-plus/es/components/alert/index';
import { ElBadge } from 'element-plus/es/components/badge/index';
import { ElButton } from 'element-plus/es/components/button/index';
import { ElCascader } from 'element-plus/es/components/cascader/index';
import { ElCheckbox, ElCheckboxButton, ElCheckboxGroup } from 'element-plus/es/components/checkbox/index';
import { ElCol } from 'element-plus/es/components/col/index';
import { ElCollapse, ElCollapseItem } from 'element-plus/es/components/collapse/index';
import { ElColorPicker } from 'element-plus/es/components/color-picker/index';
import { ElAside, ElContainer, ElFooter, ElHeader, ElMain } from 'element-plus/es/components/container/index';
import { ElDatePicker } from 'element-plus/es/components/date-picker/index';
import { ElDialog } from 'element-plus/es/components/dialog/index';
import { ElDivider } from 'element-plus/es/components/divider/index';
import { ElDropdown, ElDropdownItem, ElDropdownMenu } from 'element-plus/es/components/dropdown/index';
import { ElEmpty } from 'element-plus/es/components/empty/index';
import { ElForm, ElFormItem } from 'element-plus/es/components/form/index';
import { ElIcon } from 'element-plus/es/components/icon/index';
import { ElInput } from 'element-plus/es/components/input/index';
import { ElInputNumber } from 'element-plus/es/components/input-number/index';
import { ElLink } from 'element-plus/es/components/link/index';
import { ElMenu, ElMenuItem, ElMenuItemGroup, ElSubMenu } from 'element-plus/es/components/menu/index';
import { ElPopconfirm } from 'element-plus/es/components/popconfirm/index';
import { ElPopover } from 'element-plus/es/components/popover/index';
import { ElRadio, ElRadioButton, ElRadioGroup } from 'element-plus/es/components/radio/index';
import { ElRate } from 'element-plus/es/components/rate/index';
import { ElRow } from 'element-plus/es/components/row/index';
import { ElScrollbar } from 'element-plus/es/components/scrollbar/index';
import { ElOption, ElOptionGroup, ElSelect } from 'element-plus/es/components/select/index';
import { ElSlider } from 'element-plus/es/components/slider/index';
import { ElSwitch } from 'element-plus/es/components/switch/index';
import { ElTable, ElTableColumn } from 'element-plus/es/components/table/index';
import { ElTabPane, ElTabs } from 'element-plus/es/components/tabs/index';
import { ElTag } from 'element-plus/es/components/tag/index';
import { ElText } from 'element-plus/es/components/text/index';
import { ElTimePicker } from 'element-plus/es/components/time-picker/index';
import { ElTimeSelect } from 'element-plus/es/components/time-select/index';
import { ElTooltip } from 'element-plus/es/components/tooltip/index';
import { ElTransfer } from 'element-plus/es/components/transfer/index';
import { ElTree } from 'element-plus/es/components/tree/index';
import { ElTreeSelect } from 'element-plus/es/components/tree-select/index';
import { ElUpload } from 'element-plus/es/components/upload/index';

const COMPONENTS: any[] = [
  ElAlert, ElBadge, ElButton, ElCascader, ElCheckbox, ElCheckboxButton, ElCheckboxGroup, ElCol, ElCollapse, ElCollapseItem,
  ElColorPicker, ElAside, ElContainer, ElFooter, ElHeader, ElMain, ElDatePicker, ElDialog, ElDivider, ElDropdown,
  ElDropdownItem, ElDropdownMenu, ElEmpty, ElForm, ElFormItem, ElIcon, ElInput, ElInputNumber, ElLink, ElMenu, ElMenuItem,
  ElMenuItemGroup, ElSubMenu, ElPopconfirm, ElPopover, ElRadio, ElRadioButton, ElRadioGroup, ElRate, ElRow, ElScrollbar,
  ElOption, ElOptionGroup, ElSelect, ElSlider, ElSwitch, ElTable, ElTableColumn, ElTabPane, ElTabs, ElTag, ElText,
  ElTimePicker, ElTimeSelect, ElTooltip, ElTransfer, ElTree, ElTreeSelect, ElUpload
];

export const registerElementComponents = (app: App) => {
  COMPONENTS.forEach((c) => {
    if (c && typeof c.name === 'string' && !app.component(c.name)) app.component(c.name, c);
  });
};
