<template>
  <div class="list-page">
    <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
      <SurfaceCard v-show="showSearch" class="filter-card">
        <el-form ref="queryFormRef" :model="queryParams" :inline="true">
          <el-form-item :label="proxy.$t('role.authUser.table.userName')" prop="userName">
            <el-input v-model="queryParams.userName" :placeholder="proxy.$t('user.searchPlaceholder.userName')" clearable @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item :label="proxy.$t('role.authUser.table.phonenumber')" prop="phonenumber">
            <el-input v-model="queryParams.phonenumber" :placeholder="proxy.$t('user.searchPlaceholder.phonenumber')" clearable @keyup.enter="handleQuery" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="Search" @click="handleQuery">{{ proxy.$t('role.search') }}</el-button>
            <el-button @click="resetQuery">{{ proxy.$t('role.reset') }}</el-button>
          </el-form-item>
        </el-form>
      </SurfaceCard>
    </transition>
    <SurfaceCard class="table-card">
      <PageHeader title="角色授权用户" :total="total">
        <template #actions>
          <el-row class="list-toolbar">
            <el-col :span="1.5">
              <el-button v-hasPermi="['system:role:add']" type="primary" icon="Plus" @click="openSelectUser">{{ proxy.$t('role.authUser.addUser') }}</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['system:role:remove']" type="danger" plain icon="CircleClose" :disabled="multiple" @click="cancelAuthUserAll">
                {{ proxy.$t('role.authUser.batchCancel') }}
              </el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button icon="Close" @click="handleClose">{{ proxy.$t('role.close') }}</el-button>
            </el-col>
            <right-toolbar v-model:show-search="showSearch" :search="true" @query-table="getList"></right-toolbar>
          </el-row>
        </template>
      </PageHeader>
      <el-table v-loading="loading" border :data="userList" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="55" align="center" />
        <el-table-column :label="proxy.$t('role.authUser.table.userName')" prop="userName" :show-overflow-tooltip="true" />
        <el-table-column :label="proxy.$t('role.authUser.table.nickName')" prop="nickName" :show-overflow-tooltip="true" />
        <el-table-column :label="proxy.$t('role.authUser.table.email')" prop="email" :show-overflow-tooltip="true" />
        <el-table-column :label="proxy.$t('role.authUser.table.phonenumber')" prop="phonenumber" :show-overflow-tooltip="true" />
        <el-table-column :label="proxy.$t('role.authUser.table.status')" align="center" prop="status">
          <template #default="scope">
            <dict-tag :options="sys_normal_disable" :value="scope.row.status" />
          </template>
        </el-table-column>
        <el-table-column :label="proxy.$t('role.authUser.table.createTime')" align="center" prop="createTime" width="180">
          <template #default="scope">
            <span>{{ scope.row.createTime }}</span>
          </template>
        </el-table-column>
        <el-table-column :label="proxy.$t('role.authUser.table.operation')" align="center" class-name="small-padding fixed-width">
          <template #default="scope">
            <el-tooltip :content="proxy.$t('role.authUser.cancelAuth')" placement="top">
              <el-button v-hasPermi="['system:role:remove']" link type="primary" icon="CircleClose" @click="cancelAuthUser(scope.row)"> </el-button>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>

      <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
      <select-user ref="selectRef" :role-id="queryParams.roleId" @ok="handleQuery" />
    </SurfaceCard>
  </div>
</template>

<script setup name="AuthUser" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { allocatedUserList, authUserCancel, authUserCancelAll } from '@/api/system/role';
import { UserQuery } from '@/api/system/user/types';
import { UserVO } from '@/api/system/user/types';
import SelectUser from './selectUser.vue';
import { RouteLocationNormalized } from 'vue-router';

const route = useRoute();
const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const { sys_normal_disable } = toRefs<any>(proxy?.useDict('sys_normal_disable'));

const userList = ref<UserVO[]>([]);
const loading = ref(true);
const showSearch = ref(true);
const multiple = ref(true);
const total = ref(0);
const userIds = ref<Array<string | number>>([]);

const queryFormRef = ref<ElFormInstance>();
const selectRef = ref<InstanceType<typeof SelectUser>>();

const queryParams = reactive<UserQuery>({
  pageNum: 1,
  pageSize: 10,
  roleId: route.params.roleId as string,
  userName: undefined,
  phonenumber: undefined
});

/** 查询授权用户列表 */
const getList = async () => {
  loading.value = true;
  const res = await allocatedUserList(queryParams);
  userList.value = res.rows;
  total.value = res.total;
  loading.value = false;
};
// 返回按钮
const handleClose = () => {
  const obj: RouteLocationNormalized = {
    path: '/system/role',
    fullPath: '',
    hash: '',
    matched: [],
    meta: undefined,
    name: undefined,
    params: undefined,
    query: undefined,
    redirectedFrom: undefined
  };
  proxy?.$tab.closeOpenPage(obj);
};
/** 搜索按钮操作 */
const handleQuery = () => {
  queryParams.pageNum = 1;
  getList();
};
/** 重置按钮操作 */
const resetQuery = () => {
  queryFormRef.value?.resetFields();
  handleQuery();
};
// 多选框选中数据
const handleSelectionChange = (selection: UserVO[]) => {
  userIds.value = selection.map((item) => item.userId);
  multiple.value = !selection.length;
};
/** 打开授权用户表弹窗 */
const openSelectUser = () => {
  selectRef.value?.show();
};
/** 取消授权按钮操作 */
const cancelAuthUser = async (row: UserVO) => {
  await proxy?.$modal.confirm(proxy?.$t('role.authUser.cancelAuthConfirm', { name: row.userName }, '确认要取消该用户"' + row.userName + '"角色吗？'));
  await authUserCancel({ userId: row.userId, roleId: queryParams.roleId });
  await getList();
  proxy?.$modal.msgSuccess(proxy?.$t('role.authUser.cancelAuthSuccess', '取消授权成功'));
};
/** 批量取消授权按钮操作 */
const cancelAuthUserAll = async () => {
  const roleId = queryParams.roleId;
  const uIds = userIds.value.join(',');
  await proxy?.$modal.confirm(proxy?.$t('role.authUser.batchCancelConfirm', '是否取消选中用户授权数据项?'));
  await authUserCancelAll({ roleId: roleId, userIds: uIds });
  await getList();
  proxy?.$modal.msgSuccess(proxy?.$t('role.authUser.cancelAuthSuccess', '取消授权成功'));
};

onMounted(() => {
  getList();
});
</script>
