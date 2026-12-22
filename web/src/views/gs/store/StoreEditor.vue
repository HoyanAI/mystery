<template>
  <el-dialog v-model="visible" :title="title" width="min(560px, 96vw)" append-to-body :before-close="beforeClose">
    <el-form ref="storeFormRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="门店编码" prop="storeCode">
        <el-input v-model="form.storeCode" :disabled="!!form.storeId" maxlength="64" placeholder="请输入门店编码" />
      </el-form-item>
      <el-form-item label="门店名称" prop="storeName">
        <el-input v-model="form.storeName" maxlength="100" placeholder="请输入门店名称" />
      </el-form-item>
      <el-form-item label="省份" prop="province">
        <el-input v-model="form.province" maxlength="50" placeholder="请输入省份" />
      </el-form-item>
      <el-form-item label="城市" prop="city">
        <el-input v-model="form.city" maxlength="50" placeholder="请输入城市" />
      </el-form-item>
      <el-form-item label="大区" prop="region">
        <el-input v-model="form.region" maxlength="50" placeholder="请输入大区" />
      </el-form-item>
      <el-form-item label="小区" prop="subRegion">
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
        <el-button type="primary" :loading="saving" @click="submitForm">确 定</el-button>
        <el-button :disabled="saving" @click="visible = false">取 消</el-button>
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

watch(visible, (open) => {
  if (!open) return;
  form.value = { ...emptyStore, ...props.initialStore };
  storeFormRef.value?.clearValidate();
}, { immediate: true });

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
