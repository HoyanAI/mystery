<template>
  <div class="app-container p-2">
    <PageHeader title="邮件记录" subtitle="系统发出的邀请、通知与提醒邮件" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_MAIL" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">
        <SurfaceCard v-show="showSearch" tier="lowest" class="filter-card">
          <el-form ref="queryFormRef" :model="queryParams" :inline="true">
            <el-form-item label="收件地址" prop="toAddress">
              <el-input v-model="queryParams.toAddress" placeholder="请输入收件地址" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="业务类型" prop="bizType">
              <el-select v-model="queryParams.bizType" placeholder="全部" clearable style="width: 160px">
                <el-option v-for="(label, value) in MAIL_BIZ_TYPE" :key="value" :label="label" :value="value" />
              </el-select>
            </el-form-item>
            <el-form-item label="状态" prop="status">
              <el-select v-model="queryParams.status" placeholder="全部" clearable style="width: 200px">
                <el-option v-for="opt in mailStatusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
              <el-button icon="Refresh" @click="resetQuery">重置</el-button>
            </el-form-item>
          </el-form>
        </SurfaceCard>
      </transition>

      <SurfaceCard tier="lowest" no-pad class="table-card">
        <div class="table-actions">
          <el-row :gutter="10" class="mb8">
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </el-row>
        </div>
        <el-table v-loading="loading" border :data="mailList">
          <el-table-column label="收件地址" align="center" prop="toAddress" show-overflow-tooltip />
          <el-table-column label="主题" align="center" prop="subject" show-overflow-tooltip />
          <el-table-column label="业务类型" align="center" width="120">
            <template #default="scope">{{ bizTypeLabel(scope.row.bizType) }}</template>
          </el-table-column>
          <el-table-column label="业务编号" align="center" prop="bizId" width="170" />
          <el-table-column label="状态" align="center" min-width="190">
            <template #default="scope">
              <el-tag :type="statusMeta(MAIL_STATUS, scope.row.status).type">{{ statusMeta(MAIL_STATUS, scope.row.status).label }}</el-tag>
              <div v-if="scope.row.status === 'failed' && scope.row.error" class="mail-error">{{ scope.row.error }}</div>
            </template>
          </el-table-column>
          <el-table-column label="发送时间" align="center" width="170">
            <template #default="scope">{{ proxy?.parseTime(scope.row.sendTime) }}</template>
          </el-table-column>
        </el-table>

        <div class="table-pagination">
          <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
        </div>
      </SurfaceCard>
    </template>
  </div>
</template>

<script setup name="GsMail" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { listMail } from '@/api/gs/mail';
import { MailQuery, MailVO } from '@/api/gs/mail/types';
import { isDefaultTenant } from '../common/tenant';
import { MAIL_BIZ_TYPE, MAIL_STATUS, bizTypeLabel, mailStatusOptions } from './status';
import { statusMeta } from '../visitor/status';

const BRAND_TENANT_TIP_MAIL = '邮件记录属于品牌租户，请先在左下角切换到品牌租户';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const defaultTenant = computed(() => isDefaultTenant());

const loading = ref(false);
const showSearch = ref(true);
const total = ref(0);
const mailList = ref<MailVO[]>([]);
const queryFormRef = ref<ElFormInstance>();
const queryParams = ref<Partial<MailQuery>>({ pageNum: 1, pageSize: 10, bizType: '', status: '', toAddress: '' });

const getList = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await listMail(queryParams.value);
    mailList.value = res.rows;
    total.value = res.total;
  } finally {
    loading.value = false;
  }
};
const handleQuery = () => {
  queryParams.value.pageNum = 1;
  getList();
};
const resetQuery = () => {
  queryFormRef.value?.resetFields();
  handleQuery();
};

onMounted(getList);
</script>

<style scoped>
.mail-error {
  margin-top: 4px;
  color: var(--el-color-danger);
  font-size: 12px;
}
</style>
