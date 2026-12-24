<template>
  <el-checkbox v-model="expanded" @change="toggleExpand">{{ $t('role.menuPermissions.expandCollapse') }}</el-checkbox>
  <el-checkbox v-model="all" @change="toggleAll">{{ $t('role.menuPermissions.selectAll') }}</el-checkbox>
  <el-checkbox v-model="linked">{{ $t('role.menuPermissions.parentChild') }}</el-checkbox>
  <el-tree
    :key="Number(linked)"
    ref="tree"
    class="tree-border"
    :data="options"
    show-checkbox
    node-key="id"
    :check-strictly="!linked"
    :empty-text="$t('role.menuPermissions.loading')"
    @check="handleCheck"
  />
</template>

<script setup lang="ts" name="MenuPermissionTree">
import { computed, nextTick, onMounted, ref, shallowRef, watch } from 'vue';
import type { MenuTreeOption, RoleMenuTree } from '@/api/system/menu/types';
import { projectMenu } from '@/utils/projectMenu';

type MenuId = MenuTreeOption['id'];
const props = defineProps<{ source: RoleMenuTree }>();
const linked = defineModel<boolean>({ required: true });
const tree = ref<ElTreeInstance>();
const expanded = ref(false);
const all = ref(false);
const projectKey = 'gs-project-group';
const { menus, checkedKeys } = props.source;
const groups = menus.filter((menu) => projectMenu.directories.some((dir) => dir.id === String(menu.id)));
const pages = groups
  .flatMap((group) => group.children ?? [])
  .map((page) => (String(page.id) === projectMenu.config.id ? { ...page, label: projectMenu.config.title } : page));

// 联动时后端省略已选子项的父编号。独立授权或只勾了目录时，保留可单独操作的真实目录。
function buildOptions(ids: MenuId[]) {
  if (!groups.length) return menus;
  const selected = new Set(ids.map(String));
  const directories = groups
    .filter(
      (group) =>
        !linked.value || !group.children?.length || (selected.has(String(group.id)) && !group.children.some((page) => selected.has(String(page.id))))
    )
    .map((group) => ({ ...group, children: [], label: `${group.label}（目录权限）` }));
  const project = {
    ...groups[0],
    id: projectKey,
    label: projectMenu.title,
    children: [...pages, ...directories]
  };
  return menus.filter((menu) => menu !== groups[1]).map((menu) => (menu === groups[0] ? project : menu));
}

const options = shallowRef(buildOptions(checkedKeys));

function collectIds(nodes: MenuTreeOption[]): MenuId[] {
  return nodes.flatMap((node) => [node.id, ...collectIds(node.children ?? [])]);
}
const available = new Set(collectIds(menus).map(String));
const selectable = computed(() => collectIds(options.value).filter((id) => id !== projectKey));
// 受套餐或经办人权限限制，编辑时可能有不能在当前树上操作的既有授权。
const retained = checkedKeys.filter((id) => !available.has(String(id)));

function getMenuIds(cascade = linked.value) {
  const ids = [...tree.value!.getHalfCheckedKeys(), ...tree.value!.getCheckedKeys()].filter((id) => id !== projectKey);
  if (cascade) {
    const selected = new Set(ids.map(String));
    for (const group of groups) {
      if (!selected.has(String(group.id)) && group.children?.some((page) => selected.has(String(page.id)))) {
        ids.push(group.id);
      }
    }
  }
  return [...ids, ...retained];
}

function handleCheck(node?: MenuTreeOption) {
  // 关闭联动后，项目复选框只代表两项目录权限，不连带页面和按钮。
  if (!linked.value && groups.length) {
    const project = tree.value!.getNode(projectKey);
    if (node?.id === projectKey) {
      groups.forEach((group) => tree.value!.setChecked(group.id, project.checked, false));
    }
    const count = groups.filter((group) => tree.value!.getNode(group.id).checked).length;
    project.checked = count === groups.length;
    project.indeterminate = count > 0 && !project.checked;
  }
  const checked = tree.value!.getCheckedKeys().filter((id) => id !== projectKey);
  all.value = checked.length > 0 && checked.length === selectable.value.length;
}

function toggleAll() {
  tree.value!.setCheckedKeys(all.value ? selectable.value : []);
  handleCheck();
}

function toggleExpand() {
  for (const option of options.value) {
    tree.value!.getNode(option.id).expanded = expanded.value;
  }
}

function restore(ids: MenuId[]) {
  // 页面自身可独立授权，回显时不能把其下所有按钮一起勾上。
  ids.forEach((id) => tree.value!.setChecked(id, true, false));
  handleCheck();
}

onMounted(() => restore(checkedKeys));
watch(linked, async (_, previous) => {
  const ids = getMenuIds(previous);
  const open = options.value.filter((option) => tree.value!.getNode(option.id).expanded);
  options.value = buildOptions(ids);
  await nextTick();
  restore(ids);
  open.forEach((option) => tree.value!.getNode(option.id).expand());
});
defineExpose({ getMenuIds });
</script>
