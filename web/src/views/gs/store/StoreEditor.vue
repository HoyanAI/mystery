<template>
  <el-dialog
    v-model="visible"
    :title="title"
    class="gs-store-editor"
    width="min(560px, calc(100vw - 2 * var(--space-4)))"
    append-to-body
    :before-close="beforeClose"
  >
    <el-form ref="storeFormRef" :model="form" :rules="rules" label-position="top" class="store-editor-form">
      <el-form-item label="门店编码" prop="storeCode" class="store-editor-field-half">
        <el-input v-model="form.storeCode" :disabled="!!form.storeId" maxlength="64" placeholder="请输入门店编码" />
      </el-form-item>
      <el-form-item label="门店名称" prop="storeName" class="store-editor-field-half">
        <el-input v-model="form.storeName" maxlength="100" placeholder="请输入门店名称" />
      </el-form-item>
      <el-form-item label="省份" prop="province" class="store-editor-field-half">
        <el-input v-model="form.province" maxlength="50" placeholder="请输入省份" />
      </el-form-item>
      <el-form-item label="城市" prop="city" class="store-editor-field-half">
        <el-input v-model="form.city" maxlength="50" placeholder="请输入城市" />
      </el-form-item>
      <el-form-item label="大区" prop="region" class="store-editor-field-half">
        <el-input v-model="form.region" maxlength="50" placeholder="请输入大区" />
      </el-form-item>
      <el-form-item label="小区" prop="subRegion" class="store-editor-field-half">
        <el-input v-model="form.subRegion" maxlength="50" placeholder="请输入小区" />
      </el-form-item>
      <el-form-item label="地址" prop="address">
        <el-input v-model="form.address" maxlength="200" placeholder="请输入地址" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-radio-group v-model="form.status">
          <el-radio v-for="opt in statusOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="form.remark" type="textarea" maxlength="500" placeholder="请输入备注" />
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="dialog-footer">
        <el-button :disabled="saving" @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">{{ form.storeId ? '保存修改' : '新增门店' }}</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup name="GsStoreEditor" lang="ts">
import { ref, watch } from 'vue';
import type { FormInstance } from 'element-plus';
import { addStore, updateStore } from '@/api/gs/store';
import type { StoreForm } from '@/api/gs/store/types';
import modal from '@/plugins/modal';
import { statusOptions } from './status';

const visible = defineModel<boolean>({ required: true });
const props = defineProps<{ title: string; initialStore?: StoreForm }>();
const emit = defineEmits<{ saved: [] }>();
const storeFormRef = ref<FormInstance>();
const saving = ref(false);
const emptyStore: StoreForm = {
  storeCode: '',
  storeName: '',
  province: '',
  city: '',
  region: '',
  subRegion: '',
  address: '',
  status: '0',
  remark: ''
};
const form = ref<StoreForm>({ ...emptyStore });
const rules = {
  storeCode: [{ required: true, whitespace: true, message: '门店编码不能为空', trigger: 'blur' }],
  storeName: [{ required: true, whitespace: true, message: '门店名称不能为空', trigger: 'blur' }],
  city: [{ required: true, whitespace: true, message: '城市不能为空', trigger: 'blur' }]
};

watch(
  visible,
  (open) => {
    if (!open) return;
    form.value = { ...emptyStore, ...props.initialStore };
    storeFormRef.value?.clearValidate();
  },
  { immediate: true }
);

const beforeClose = (done: () => void) => {
  if (!saving.value) done();
};

const submitForm = async () => {
  if (saving.value || !storeFormRef.value) return;
  saving.value = true;
  try {
    const valid = await storeFormRef.value.validate().catch(() => false);
    if (!valid) return;
    if (form.value.storeId) await updateStore(form.value);
    else await addStore(form.value);
    modal.msgSuccess('操作成功');
    visible.value = false;
    emit('saved');
  } finally {
    saving.value = false;
  }
};
</script>

<style lang="scss">
// 弹窗挂载在 body，限制总高度，仅让中部表单滚动。
.el-overlay .el-overlay-dialog .el-dialog.gs-store-editor {
  display: flex;
  flex-direction: column;
  max-height: calc(100vh - 2 * var(--space-4));
  max-height: calc(100dvh - 2 * var(--space-4));

  .el-dialog__header,
  .el-dialog__footer {
    flex-shrink: 0;
  }

  .el-dialog__body {
    min-height: 0;
    max-height: none !important;
    overflow-y: auto;
  }

  .store-editor-form {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--space-3);
    align-items: start;

    > .el-form-item {
      grid-column: 1 / -1;
      margin-bottom: 0;
      min-width: 0;

      &.store-editor-field-half {
        grid-column: auto;
      }
    }

    .el-form-item__label {
      margin-bottom: var(--space-1);
      font-weight: 500;
    }

    .el-form-item__error {
      position: static;
      flex-basis: 100%;
      padding-top: var(--space-1);
      line-height: var(--el-font-line-height-primary);
    }

    @media (max-width: 559px) {
      grid-template-columns: minmax(0, 1fr);
    }
  }
}
</style>
