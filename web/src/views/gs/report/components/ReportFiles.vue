<template>
  <div v-loading="loading">
    <div class="mb-2">
      <el-button v-hasPermi="['gs:reportFile:upload']" type="primary" icon="Upload" @click="openUpload()">上传新报告</el-button>
    </div>
    <el-empty v-if="!list.length" description="还没有上传的报告" :image-size="60" />
    <el-table v-else border :data="list" row-key="fileId">
      <el-table-column type="expand">
        <template #default="scope">
          <el-table border size="small" :data="scope.row.versions">
            <el-table-column label="版本" width="70" align="center">
              <template #default="v">v{{ v.row.versionNo }}</template>
            </el-table-column>
            <el-table-column label="文件名" prop="fileName" show-overflow-tooltip />
            <el-table-column label="大小" width="90" align="right">
              <template #default="v">{{ sizeText(v.row.fileSize) }}</template>
            </el-table-column>
            <el-table-column label="上传人" prop="createBy" width="110" />
            <el-table-column label="上传时间" width="170" align="center">
              <template #default="v">{{ proxy?.parseTime(v.row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" align="center">
              <template #default="v">
                <el-button link type="primary" @click="openFile(scope.row, v.row)">{{ fileKind(v.row.contentType, v.row.fileName) === 'pdf' ? '预览' : '下载' }}</el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </el-table-column>
      <el-table-column label="标题" prop="title" show-overflow-tooltip />
      <el-table-column label="状态" align="center" width="90">
        <template #default="scope">
          <el-tag :type="fileStatusMeta(scope.row.status).type">{{ fileStatusMeta(scope.row.status).label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="当前版本" align="center" width="90">
        <template #default="scope">v{{ scope.row.currentVersion }}</template>
      </el-table-column>
      <el-table-column label="发布时间" align="center" width="170">
        <template #default="scope">{{ proxy?.parseTime(scope.row.publishedTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="260">
        <template #default="scope">
          <el-button v-hasPermi="['gs:reportFile:upload']" link type="primary" @click="openUpload(scope.row)">上传新版本</el-button>
          <el-button v-if="scope.row.status !== 'published'" v-hasPermi="['gs:reportFile:publish']" link type="success" @click="handlePublish(scope.row)">发布</el-button>
          <el-button v-else v-hasPermi="['gs:reportFile:publish']" link type="warning" @click="handleWithdraw(scope.row)">撤下</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dlg.visible" :title="dlg.fileId ? '上传新版本' : '上传新报告'" width="480px" append-to-body destroy-on-close>
      <el-form label-width="70px">
        <el-form-item label="标题">
          <el-input v-model="dlg.title" maxlength="100" :disabled="!!dlg.fileId" placeholder="请输入报告标题" />
        </el-form-item>
        <el-form-item label="文件">
          <el-upload ref="uploadRef" :limit="1" :accept="UPLOAD_ACCEPT" :auto-upload="false" :on-change="onPick" :on-remove="() => (dlg.file = null)" :on-exceed="onExceed">
            <el-button>选择文件</el-button>
            <template #tip><div class="el-upload__tip">支持 pdf、docx、xlsx、pptx、jpg、png，不超过 50MB</div></template>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dlg.visible = false">取 消</el-button>
        <el-button type="primary" :loading="dlg.saving" @click="submit">上 传</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="preview.visible" :title="preview.title" width="80%" top="4vh" append-to-body destroy-on-close>
      <iframe v-if="preview.url" :src="preview.url" class="pdf" />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import type { UploadFile, UploadFiles, UploadInstance } from 'element-plus';
import { fetchReportBlob, getReportFileUrl, listReportFiles, publishReportFile, uploadReportFile, withdrawReportFile } from '@/api/gs/report';
import type { ReportFileVO, ReportFileVersion } from '@/api/gs/report/types';
import { ask } from '../../common/confirm';
import { UPLOAD_ACCEPT, fileKind, fileStatusMeta, needsAuthFetch, sizeText, validateUpload } from '../report';

const props = defineProps<{ taskId: number | string }>();
const emit = defineEmits<{ (e: 'changed'): void }>();
const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const loading = ref(false);
const list = ref<ReportFileVO[]>([]);
const uploadRef = ref<UploadInstance>();
const dlg = reactive<{ visible: boolean; saving: boolean; fileId?: number | string; title: string; file: File | null }>({ visible: false, saving: false, title: '', file: null });
const preview = reactive({ visible: false, title: '', url: '' });
let blobUrls: string[] = [];

const load = async () => {
  loading.value = true;
  try {
    const res = await listReportFiles(props.taskId);
    list.value = res.data;
  } finally {
    loading.value = false;
  }
};

const openUpload = (row?: ReportFileVO) => {
  dlg.fileId = row?.fileId;
  dlg.title = row?.title ?? '';
  dlg.file = null;
  dlg.visible = true;
};

const onPick = (f: UploadFile, _fs: UploadFiles) => {
  dlg.file = f.raw ?? null;
};
const onExceed = () => proxy?.$modal.msgWarning('只能选择一个文件，请先移除已选文件');

const submit = async () => {
  const err = validateUpload(dlg.file, dlg.title);
  if (err) {
    proxy?.$modal.msgError(err);
    return;
  }
  dlg.saving = true;
  try {
    await uploadReportFile({ taskId: props.taskId, title: dlg.title.trim(), file: dlg.file as File, fileId: dlg.fileId });
    proxy?.$modal.msgSuccess(dlg.fileId ? '上传成功。新版本需重新发布后客户才能看到' : '上传成功。发布后客户才能看到');
    dlg.visible = false;
    await load();
    emit('changed');
  } finally {
    dlg.saving = false;
  }
};

const handlePublish = async (row: ReportFileVO) => {
  if (!(await ask(proxy?.$modal.confirm(`发布「${row.title}」后客户可见，确认发布？`)))) return;
  await publishReportFile(row.fileId);
  proxy?.$modal.msgSuccess('已发布');
  await load();
  emit('changed');
};

const handleWithdraw = async (row: ReportFileVO) => {
  if (!(await ask(proxy?.$modal.confirm(`撤下「${row.title}」后客户不再可见，确认撤下？`)))) return;
  await withdrawReportFile(row.fileId);
  proxy?.$modal.msgSuccess('已撤下');
  await load();
  emit('changed');
};

const openFile = async (row: ReportFileVO, v: ReportFileVersion) => {
  try {
    const res = await getReportFileUrl(row.fileId, v.versionNo);
    let url = res.data.url;
    if (needsAuthFetch(url)) {
      let blob: Blob;
      try {
        blob = await fetchReportBlob(url);
      } catch (e: any) {
        // 取文件的错误响应不经过拦截器，这里提示
        proxy?.$modal.msgError(e?.message || '无法打开文件');
        return;
      }
      const u = URL.createObjectURL(blob);
      blobUrls.push(u);
      url = u;
    }
    if (res.data.inline && fileKind(v.contentType, v.fileName) === 'pdf') {
      preview.title = v.fileName;
      preview.url = url;
      preview.visible = true;
    } else {
      const a = document.createElement('a');
      a.href = url;
      a.download = v.fileName;
      a.target = '_blank';
      a.click();
    }
  } catch (e: any) {
    // 取地址请求带 silentError，拦截器不提示，这里是唯一提示
    proxy?.$modal.msgError(e?.message || '无法打开文件');
  }
};

watch(() => props.taskId, load, { immediate: true });
onBeforeUnmount(() => {
  blobUrls.forEach((u) => URL.revokeObjectURL(u));
  blobUrls = [];
});
</script>

<style scoped>
.mb-2 { margin-bottom: 8px; }
.pdf { width: 100%; height: 78vh; border: 0; }
</style>
