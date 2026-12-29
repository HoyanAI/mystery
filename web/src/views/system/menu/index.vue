<template>
  <div class="app-container p-2">
    <PageHeader title="菜单管理" subtitle="管理系统菜单与按钮权限" />
    <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
      <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
            <el-form-item :label="proxy.$t('menu.menuName')" prop="menuName">
              <el-input v-model="queryParams.menuName" :placeholder="proxy.$t('menu.menuNamePlaceholder')" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item :label="proxy.$t('menu.status')" prop="status">
              <el-select v-model="queryParams.status" :placeholder="proxy.$t('menu.menuStatus')" clearable>
                <el-option v-for="dict in sys_normal_disable" :key="dict.value" :label="dict.label" :value="dict.value" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" icon="Search" @click="handleQuery">{{ proxy.$t('menu.search') }}</el-button>
              <el-button icon="Refresh" @click="resetQuery">{{ proxy.$t('menu.reset') }}</el-button>
            </el-form-item>
        </el-form>
      </SurfaceCard>
    </transition>

    <SurfaceCard tier="lowest" no-pad class="table-card">
      <div class="table-actions">
        <el-row class="list-toolbar mb8">
          <el-col :span="1.5">
            <el-button v-hasPermi="['system:menu:add']" type="primary" icon="Plus" @click="handleAdd()">{{ proxy.$t('menu.add') }}</el-button>
          </el-col>
          <el-col :span="1.5">
            <el-button icon="Sort" @click="handleToggleExpandAll">{{ proxy.$t('menu.expandCollapse') }}</el-button>
          </el-col>
          <el-col :span="1.5">
            <el-button type="danger" plain icon="Delete" @click="handleCascadeDelete" :loading="deleteLoading">{{ proxy.$t('menu.cascadeDelete') }}</el-button>
          </el-col>
          <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
        </el-row>
      </div>

      <el-table
        ref="menuTableRef"
        v-loading="loading"
        :data="menuList"
        row-key="menuId"
        border
        :tree-props="{ children: 'children', hasChildren: 'hasChildren' }"
        :default-expand-all="isExpandAll"
      >
        <el-table-column prop="menuName" :label="proxy.$t('menu.menuName')" :show-overflow-tooltip="true" width="160"></el-table-column>
        <el-table-column prop="icon" :label="proxy.$t('menu.icon')" align="center" width="100">
          <template #default="scope">
            <svg-icon v-if="scope.row.menuType !== 'F'" :icon-class="displayMenuIcon(scope.row)" />
          </template>
        </el-table-column>
        <el-table-column prop="orderNum" :label="proxy.$t('menu.sort')" width="60"></el-table-column>
        <el-table-column prop="perms" :label="proxy.$t('menu.permissions')" :show-overflow-tooltip="true"></el-table-column>
        <el-table-column prop="component" :label="proxy.$t('menu.component')" :show-overflow-tooltip="true"></el-table-column>
        <el-table-column prop="status" :label="proxy.$t('menu.status')" width="80">
          <template #default="scope">
            <dict-tag :options="sys_normal_disable" :value="scope.row.status" />
          </template>
        </el-table-column>
        <el-table-column :label="proxy.$t('menu.createTime')" align="center" prop="createTime">
          <template #default="scope">
            <span>{{ scope.row.createTime }}</span>
          </template>
        </el-table-column>
        <el-table-column fixed="right" :label="proxy.$t('menu.operation')" width="180">
          <template #default="scope">
            <el-tooltip :content="proxy.$t('menu.edit')" placement="top">
              <el-button v-hasPermi="['system:menu:edit']" link type="primary" icon="Edit" @click="handleUpdate(scope.row)" />
            </el-tooltip>
            <el-tooltip :content="proxy.$t('menu.add')" placement="top">
              <el-button v-hasPermi="['system:menu:add']" link type="primary" icon="Plus" @click="handleAdd(scope.row)" />
            </el-tooltip>
            <el-tooltip :content="proxy.$t('menu.delete')" placement="top">
              <el-button v-hasPermi="['system:menu:remove']" link type="danger" icon="Delete" @click="handleDelete(scope.row)" />
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>
    </SurfaceCard>

    <el-dialog v-model="dialog.visible" :title="dialog.title" destroy-on-close append-to-bod width="750px">
      <el-form ref="menuFormRef" :model="form" :rules="rules" label-width="100px">
        <el-row>
          <el-col :span="24">
            <el-form-item :label="proxy.$t('menu.parentMenu')">
              <el-tree-select
                v-model="form.parentId"
                :data="menuOptions"
                :props="{ value: 'menuId', label: 'menuName', children: 'children' } as any"
                value-key="menuId"
                :placeholder="proxy.$t('menu.selectParentMenu')"
                check-strictly
              />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item :label="proxy.$t('menu.menuType')" prop="menuType">
              <el-radio-group v-model="form.menuType">
                <el-radio value="M">{{ proxy.$t('menu.directory') }}</el-radio>
                <el-radio value="C">{{ proxy.$t('menu.menu') }}</el-radio>
                <el-radio value="F">{{ proxy.$t('menu.button') }}</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col v-if="form.menuType !== 'F'" :span="24">
            <el-form-item :label="proxy.$t('menu.menuIcon')" prop="icon">
              <!-- 图标选择器 -->
              <icon-select :model-value="formMenuIcon" @update:model-value="form.icon = $event" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="proxy.$t('menu.menuName')" prop="menuName">
              <el-input v-model="form.menuName" :placeholder="proxy.$t('menu.menuNamePlaceholder')" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="proxy.$t('menu.displaySort')" prop="orderNum">
              <el-input-number v-model="form.orderNum" controls-position="right" :min="0" />
            </el-form-item>
          </el-col>
          <el-col v-if="form.menuType !== 'F'" :span="12">
            <el-form-item>
              <template #label>
                <span>
                  <el-tooltip :content="proxy.$t('menu.tooltips.externalLink')" placement="top">
                    <el-icon>
                      <question-filled />
                    </el-icon> </el-tooltip
                  >{{ proxy.$t('menu.isExternalLink') }}
                </span>
              </template>
              <el-radio-group v-model="form.isFrame">
                <el-radio value="0">{{ proxy.$t('menu.yes') }}</el-radio>
                <el-radio value="1">{{ proxy.$t('menu.no') }}</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col v-if="form.menuType !== 'F'" :span="12">
            <el-form-item prop="path">
              <template #label>
                <span>
                  <el-tooltip :content="proxy.$t('menu.tooltips.routePath')" placement="top">
                    <el-icon>
                      <question-filled />
                    </el-icon>
                  </el-tooltip>
                  {{ proxy.$t('menu.routePath') }}
                </span>
              </template>
              <el-input v-model="form.path" :placeholder="proxy.$t('menu.routePathPlaceholder')" />
            </el-form-item>
          </el-col>
          <el-col v-if="form.menuType === 'C'" :span="12">
            <el-form-item prop="component">
              <template #label>
                <span>
                  <el-tooltip :content="proxy.$t('menu.tooltips.componentPath')" placement="top">
                    <el-icon>
                      <question-filled />
                    </el-icon>
                  </el-tooltip>
                  {{ proxy.$t('menu.componentPath') }}
                </span>
              </template>
              <el-input v-model="form.component" :placeholder="proxy.$t('menu.componentPathPlaceholder')" />
            </el-form-item>
          </el-col>
          <el-col v-if="form.menuType !== 'M'" :span="12">
            <el-form-item>
              <el-input v-model="form.perms" :placeholder="proxy.$t('menu.permissionCharPlaceholder')" maxlength="100" />
              <template #label>
                <span>
                  <el-tooltip :content="proxy.$t('menu.tooltips.permissionChar')" placement="top">
                    <el-icon>
                      <question-filled />
                    </el-icon>
                  </el-tooltip>
                  {{ proxy.$t('menu.permissionChar') }}
                </span>
              </template>
            </el-form-item>
          </el-col>
          <el-col v-if="form.menuType === 'C'" :span="12">
            <el-form-item>
              <el-input v-model="form.queryParam" :placeholder="proxy.$t('menu.routeParamsPlaceholder')" maxlength="255" />
              <template #label>
                <span>
                  <el-tooltip :content="proxy.$t('menu.tooltips.routeParams')" placement="top">
                    <el-icon>
                      <question-filled />
                    </el-icon>
                  </el-tooltip>
                  {{ proxy.$t('menu.routeParams') }}
                </span>
              </template>
            </el-form-item>
          </el-col>
          <el-col v-if="form.menuType === 'C'" :span="12">
            <el-form-item>
              <template #label>
                <span>
                  <el-tooltip :content="proxy.$t('menu.tooltips.isCache')" placement="top">
                    <el-icon>
                      <question-filled />
                    </el-icon>
                  </el-tooltip>
                  {{ proxy.$t('menu.isCache') }}
                </span>
              </template>
              <el-radio-group v-model="form.isCache">
                <el-radio value="0">{{ proxy.$t('menu.cache') }}</el-radio>
                <el-radio value="1">{{ proxy.$t('menu.noCache') }}</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col v-if="form.menuType !== 'F'" :span="12">
            <el-form-item>
              <template #label>
                <span>
                  <el-tooltip :content="proxy.$t('menu.tooltips.displayStatus')" placement="top">
                    <el-icon>
                      <question-filled />
                    </el-icon>
                  </el-tooltip>
                  {{ proxy.$t('menu.displayStatus') }}
                </span>
              </template>
              <el-radio-group v-model="form.visible">
                <el-radio v-for="dict in sys_show_hide" :key="dict.value" :value="dict.value">{{ dict.label }} </el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item>
              <template #label>
                <span>
                  <el-tooltip :content="proxy.$t('menu.tooltips.menuStatus')" placement="top">
                    <el-icon>
                      <question-filled />
                    </el-icon>
                  </el-tooltip>
                  {{ proxy.$t('menu.menuStatus') }}
                </span>
              </template>
              <el-radio-group v-model="form.status">
                <el-radio v-for="dict in sys_normal_disable" :key="dict.value" :value="dict.value">
                  {{ dict.label }}
                </el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="cancel">{{ proxy.$t('menu.cancel') }}</el-button>
          <el-button type="primary" @click="submitForm">{{ proxy.$t('menu.confirm') }}</el-button>
        </div>
      </template>
    </el-dialog>

    <el-dialog v-model="deleteDialog.visible" :title="proxy.$t('menu.cascadeDeleteMenu')" destroy-on-close append-to-bod width="750px">
      <el-tree
        ref="menuTreeRef"
        class="tree-border"
        :data="menuOptions"
        show-checkbox
        node-key="menuId"
        :check-strictly="false"
        :empty-text="proxy.$t('menu.messages.loading')"
        :default-expanded-keys="[0]"
        :props="{ value: 'menuId', label: 'menuName', children: 'children' } as any"
      />
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="cancelCascade">{{ proxy.$t('menu.cancel') }}</el-button>
          <el-button type="primary" @click="submitDeleteForm" :loading="deleteLoading">{{ proxy.$t('menu.confirm') }}</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Menu" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { addMenu, cascadeDelMenu, delMenu, getMenu, listMenu, updateMenu } from '@/api/system/menu';
import { MenuForm, MenuQuery, MenuVO } from '@/api/system/menu/types';
import { MenuTypeEnum } from '@/enums/MenuTypeEnum';
import { joinMenuPath, resolveMenuIcon } from '@/utils/menuIcons';

interface MenuOptionsType {
  menuId: number;
  menuName: string;
  path?: string;
  children: MenuOptionsType[] | undefined;
}

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const { sys_show_hide, sys_normal_disable } = toRefs<any>(proxy?.useDict('sys_show_hide', 'sys_normal_disable'));

const menuList = ref<MenuVO[]>([]);
const loading = ref(true);
const showSearch = ref(true);
const menuOptions = ref<MenuOptionsType[]>([]);
const isExpandAll = ref(false);

const dialog = reactive<DialogOption>({
  visible: false,
  title: ''
});

const queryFormRef = ref<ElFormInstance>();
const menuFormRef = ref<ElFormInstance>();
const initFormData = {
  path: '',
  menuId: undefined,
  parentId: 0,
  menuName: '',
  icon: '',
  menuType: MenuTypeEnum.M,
  orderNum: 1,
  isFrame: '1',
  isCache: '0',
  visible: '0',
  status: '0'
};
const data = reactive<PageData<MenuForm, MenuQuery>>({
  form: { ...initFormData },
  queryParams: {
    menuName: undefined,
    status: undefined
  },
  rules: {
    menuName: [{ required: true, message: proxy?.$t('menu.validation.menuNameRequired'), trigger: 'blur' }],
    orderNum: [{ required: true, message: proxy?.$t('menu.validation.sortRequired'), trigger: 'blur' }],
    path: [{ required: true, message: proxy?.$t('menu.validation.routePathRequired'), trigger: 'blur' }]
  }
});

const menuTableRef = ref<ElTableInstance>();

const { queryParams, form, rules } = toRefs<PageData<MenuForm, MenuQuery>>(data);

// 图标仅在显示时转换，已有菜单的原始图标配置在用户主动选择新图标时才更新。
type MenuPathNode = { menuId: string | number; path?: string; children?: MenuPathNode[] };
const collectMenuPaths = (nodes: MenuPathNode[], parentPath = ''): Map<string, string> => {
  const paths = new Map<string, string>();
  const visit = (items: MenuPathNode[], parent: string) => {
    for (const item of items) {
      const path = joinMenuPath(parent, item.path ?? '');
      paths.set(String(item.menuId), path);
      if (item.children?.length) visit(item.children, path);
    }
  };
  visit(nodes, parentPath);
  return paths;
};
const listMenuPaths = computed(() => collectMenuPaths(menuList.value));
const formMenuPaths = computed(() => collectMenuPaths(menuOptions.value));
const displayMenuIcon = (row: MenuVO) =>
  resolveMenuIcon(listMenuPaths.value.get(String(row.menuId)) ?? '', row.icon, row.menuType === MenuTypeEnum.M);
const formMenuIcon = computed(() =>
  resolveMenuIcon(
    joinMenuPath(formMenuPaths.value.get(String(form.value.parentId)) ?? '', form.value.path ?? ''),
    form.value.icon,
    form.value.menuType === MenuTypeEnum.M
  )
);
/** 查询菜单列表 */
const getList = async () => {
  loading.value = true;
  const res = await listMenu(queryParams.value);
  const data = proxy?.handleTree<MenuVO>(res.data, 'menuId');
  if (data) {
    menuList.value = data;
  }
  loading.value = false;
};
/** 查询菜单下拉树结构 */
const getTreeselect = async () => {
  menuOptions.value = [];
  const response = await listMenu();
  const menu: MenuOptionsType = { menuId: 0, menuName: proxy?.$t('menu.mainCategory') || '主类目', children: [] };
  menu.children = proxy?.handleTree<MenuOptionsType>(response.data, 'menuId');
  menuOptions.value.push(menu);
};
/** 取消按钮 */
const cancel = () => {
  reset();
  dialog.visible = false;
};
/** 表单重置 */
const reset = () => {
  form.value = { ...initFormData };
  menuFormRef.value?.resetFields();
};

/** 搜索按钮操作 */
const handleQuery = () => {
  getList();
};
/** 重置按钮操作 */
const resetQuery = () => {
  queryFormRef.value?.resetFields();
  handleQuery();
};
/** 新增按钮操作 */
const handleAdd = (row?: MenuVO) => {
  reset();
  getTreeselect();
  row && row.menuId ? (form.value.parentId = row.menuId) : (form.value.parentId = 0);
  dialog.visible = true;
  dialog.title = proxy?.$t('menu.addMenu') || '添加菜单';
};
/** 展开/折叠操作 */
const handleToggleExpandAll = () => {
  isExpandAll.value = !isExpandAll.value;
  toggleExpandAll(menuList.value, isExpandAll.value);
};
/** 展开/折叠所有 */
const toggleExpandAll = (data: MenuVO[], status: boolean) => {
  data.forEach((item: MenuVO) => {
    menuTableRef.value?.toggleRowExpansion(item, status);
    if (item.children && item.children.length > 0) toggleExpandAll(item.children, status);
  });
};
/** 修改按钮操作 */
const handleUpdate = async (row: MenuVO) => {
  reset();
  await getTreeselect();
  if (row.menuId) {
    const { data } = await getMenu(row.menuId);
    form.value = data;
  }
  dialog.visible = true;
  dialog.title = proxy?.$t('menu.editMenu') || '修改菜单';
};
/** 提交按钮 */
const submitForm = () => {
  menuFormRef.value?.validate(async (valid: boolean) => {
    if (valid) {
      form.value.menuId ? await updateMenu(form.value) : await addMenu(form.value);
      proxy?.$modal.msgSuccess(proxy?.$t('menu.messages.operationSuccess') || '操作成功');
      dialog.visible = false;
      await getList();
    }
  });
};
/** 删除按钮操作 */
const handleDelete = async (row: MenuVO) => {
  const message = proxy?.$t('menu.messages.deleteConfirm', { name: row.menuName }) || `是否确认删除名称为"${row.menuName}"的数据项?`;
  await proxy?.$modal.confirm(message);
  await delMenu(row.menuId);
  await getList();
  proxy?.$modal.msgSuccess(proxy?.$t('menu.messages.deleteSuccess') || '删除成功');
};

const deleteLoading = ref<boolean>(false);
const menuTreeRef = ref<ElTreeInstance>();

const deleteDialog = reactive<DialogOption>({
  visible: false,
  title: ''
});

/** 级联删除按钮操作 */
const handleCascadeDelete = () => {
  menuTreeRef.value?.setCheckedKeys([]);
  getTreeselect();
  deleteDialog.visible = true;
};

/** 取消按钮 */
const cancelCascade = () => {
  menuTreeRef.value?.setCheckedKeys([]);
  deleteDialog.visible = false;
};

/** 删除提交按钮 */
const submitDeleteForm = async () => {
  const menuIds = menuTreeRef.value?.getCheckedKeys();
  if (menuIds.length < 0) {
    proxy?.$modal.msgWarning(proxy?.$t('menu.messages.selectMenuToDelete') || '请选择要删除的菜单');
    return;
  }

  deleteLoading.value = true;
  await cascadeDelMenu(menuIds).finally(() => (deleteLoading.value = false));
  await getList();
  proxy?.$modal.msgSuccess(proxy?.$t('menu.messages.deleteSuccess') || '删除成功');
  deleteDialog.visible = false;
};

onMounted(() => {
  getList();
});
</script>

<style scoped lang="scss">
.tree-border {
  height: 300px;
  overflow: auto;
}
.filter-card { margin-bottom: var(--space-4, 16px); }
.table-card :deep(.el-table) { border-radius: var(--radius-lg, 16px) var(--radius-lg, 16px) 0 0; }
.table-actions { padding: 16px 16px 0; }
</style>
