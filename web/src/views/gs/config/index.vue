<template>
  <div class="config-page">
    <PageHeader title="执行配置" subtitle="审核步骤、提醒、抽检与调价规则" />
    <el-alert v-if="defaultTenant" :title="BRAND_TENANT_TIP_ROUND" type="warning" show-icon :closable="false" class="mb-2" />
    <template v-else>
      <el-alert title="配置只影响之后发布的轮次，已发布的轮次沿用发布时的配置" type="info" show-icon :closable="false" class="mb-2" />
      <SurfaceCard v-loading="loading" tier="lowest" class="config-card">
        <el-form v-if="config" label-width="150px">
          <div class="section-title">审核步骤</div>
          <el-table border :data="config.auditSteps" empty-text="暂无步骤">
            <el-table-column label="顺序" width="110" align="center">
              <template #default="scope">
                <span>{{ scope.$index + 1 }}</span>
                <el-button link icon="Top" :disabled="scope.$index === 0" @click="move(scope.$index, -1)" />
                <el-button link icon="Bottom" :disabled="scope.$index === config.auditSteps.length - 1" @click="move(scope.$index, 1)" />
              </template>
            </el-table-column>
            <el-table-column label="标识 key" width="130">
              <template #default="scope"><el-input v-model="scope.row.key" maxlength="32" /></template>
            </el-table-column>
            <el-table-column label="名称" width="160">
              <template #default="scope"><el-input v-model="scope.row.name" maxlength="50" /></template>
            </el-table-column>
            <el-table-column label="通过后去向" width="180">
              <template #default="scope">
                <el-select v-model="scope.row.passTo" style="width: 100%">
                  <el-option v-for="o in passOptions(scope.$index)" :key="o.value" :label="o.label" :value="o.value" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="可退回去向">
              <template #default="scope">
                <el-select v-model="scope.row.returnTo" multiple style="width: 100%">
                  <el-option v-for="o in returnOptions(scope.$index)" :key="o.value" :label="o.label" :value="o.value" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80" align="center">
              <template #default="scope">
                <el-button link type="danger" icon="Delete" @click="remove(scope.$index)" />
              </template>
            </el-table-column>
          </el-table>
          <el-button class="mt-2" type="primary" plain icon="Plus" @click="addStep">新增步骤</el-button>

          <div class="section-title">提醒</div>
          <el-form-item label="按小时提醒">
            <el-switch v-model="config.reminderHoursEnabled" />
            <el-input-number v-model="config.reminderHours" class="ml-3" :min="1" :max="720" :disabled="!config.reminderHoursEnabled" />
            <span class="unit">小时（待执行后超过该时长未开始）</span>
          </el-form-item>
          <el-form-item label="按天提醒">
            <el-switch v-model="config.reminderDaysEnabled" />
            <el-input-number v-model="config.reminderDays" class="ml-3" :min="1" :max="90" :disabled="!config.reminderDaysEnabled" />
            <span class="unit">天（最多 90）</span>
          </el-form-item>

          <div class="section-title">规则</div>
          <el-form-item label="QC 抽检比例">
            <el-input-number v-model="config.qcSampleRate" :min="0" :max="100" /><span class="unit">%</span>
          </el-form-item>
          <el-form-item label="调价审批比例">
            <el-input-number v-model="config.priceApprovalRatio" :min="0" :max="1000" /><span class="unit">%（上调超过该比例需审批）</span>
          </el-form-item>
          <el-form-item label="重复限制">
            <el-input-number v-model="config.repeatLimitMonths" :min="0" :max="120" /><span class="unit">个月（设为 0 仅关闭跨轮限制，同轮每人限一家店）</span>
          </el-form-item>
          <el-form-item label="申诉窗口">
            <el-input-number v-model="config.appealWindowDays" :min="0" :max="365" /><span class="unit">天</span>
          </el-form-item>
          <el-form-item label="合格线（分）">
            <el-input-number v-model="config.passLine" :min="0" :max="100" :precision="2" :controls="true" /><span class="unit">分（0–100；留空表示不修改；新租户默认 80 分）</span>
          </el-form-item>
          <el-form-item>
            <el-button v-hasPermi="['gs:config:edit']" type="primary" :loading="saving" @click="handleSave">保 存</el-button>
            <el-button @click="load">重 置</el-button>
          </el-form-item>
        </el-form>
      </SurfaceCard>
    </template>
  </div>
</template>

<script setup name="GsConfig" lang="ts">
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { getTenantConfig, saveTenantConfig } from '@/api/gs/config';
import { TenantConfig } from '@/api/gs/config/types';
import { ask } from '../common/confirm';
import { BRAND_TENANT_TIP_ROUND, isDefaultTenant } from '../common/tenant';
import { RELEASE, VISITOR, MAX_STEPS, moveStep, nextStepKey, normalizeSteps, removeStep, validateAuditSteps } from './auditSteps';

const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const defaultTenant = computed(() => isDefaultTenant());
const loading = ref(false);
const saving = ref(false);
const config = ref<TenantConfig>();

const load = async () => {
  if (defaultTenant.value) return;
  loading.value = true;
  try {
    const res = await getTenantConfig();
    config.value = res.data;
  } finally {
    loading.value = false;
  }
};

const stepLabel = (s: { key: string; name: string }) => (s.name || s.key || '(未命名)') + (s.key ? '（' + s.key + '）' : '');

/** 通过后去向：后续步骤或放行 */
const passOptions = (index: number) => {
  const steps = config.value?.auditSteps ?? [];
  return [...steps.slice(index + 1).map((s) => ({ value: s.key, label: stepLabel(s) })), { value: RELEASE, label: '放行' }];
};

/** 可退回去向：访问员或其他步骤 */
const returnOptions = (index: number) => {
  const steps = config.value?.auditSteps ?? [];
  return [{ value: VISITOR, label: '访问员' }, ...steps.filter((_, i) => i !== index).map((s) => ({ value: s.key, label: stepLabel(s) }))];
};

const addStep = () => {
  if (!config.value) return;
  const steps = config.value.auditSteps;
  if (steps.length >= MAX_STEPS) {
    proxy?.$modal.msgError('审核步骤最多 ' + MAX_STEPS + ' 步');
    return;
  }
  const key = nextStepKey(steps);
  // 新步骤加在末尾；原末步原本指向放行的改指新步骤
  const last = steps[steps.length - 1];
  if (last && last.passTo === RELEASE) last.passTo = key;
  steps.push({ key, name: '', passTo: RELEASE, returnTo: [VISITOR] });
};

const remove = (index: number) => {
  if (!config.value) return;
  config.value.auditSteps = removeStep(config.value.auditSteps, index);
};

const move = (index: number, delta: -1 | 1) => {
  if (!config.value) return;
  config.value.auditSteps = moveStep(config.value.auditSteps, index, delta);
};

const handleSave = async () => {
  if (!config.value) return;
  config.value.auditSteps = normalizeSteps(config.value.auditSteps);
  const errors = validateAuditSteps(config.value.auditSteps);
  if (errors.length) {
    proxy?.$modal.msgError(errors[0]);
    return;
  }
  if (!(await ask(proxy?.$modal.confirm('保存后只影响之后发布的轮次，已发布的轮次不变。确认保存吗？')))) return;
  saving.value = true;
  try {
    await saveTenantConfig(config.value);
    proxy?.$modal.msgSuccess('保存成功，只影响之后发布的轮次');
    await load();
  } finally {
    saving.value = false;
  }
};

onMounted(load);
</script>

<style scoped>
.config-card { padding: var(--space-4); }
.section-title { margin: 8px 0 12px; font-weight: 600; }
.unit { margin-left: 8px; color: var(--el-text-color-secondary); }
.ml-3 { margin-left: 12px; }
</style>
