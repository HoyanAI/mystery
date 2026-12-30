<template>
  <div class="list-page">
    <transition :enter-active-class="proxy?.animate.searchAnimate.enter" :leave-active-class="proxy?.animate.searchAnimate.leave">

      <SurfaceCard v-show="showSearch" class="filter-card">
          <el-form ref="queryFormRef" :model="queryParams" :inline="true">
            <el-form-item label="视频名称" prop="fileName">
              <el-input v-model="queryParams.fileName" placeholder="请输入视频名称" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="原名" prop="originalName">
              <el-input v-model="queryParams.originalName" placeholder="请输入原名" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <el-form-item label="视频格式" prop="fileSuffix">
              <el-input v-model="queryParams.fileSuffix" placeholder="请输入视频格式" clearable @keyup.enter="handleQuery" />
            </el-form-item>
            <ListFilterActions :values="[dateRangeCreateTime, queryParams.service]" :loading="loading">
              <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
              <el-button @click="resetQuery">重置</el-button>
              <template #more>
                <el-form-item label="创建时间">
                  <el-date-picker
                    v-model="dateRangeCreateTime"
                    value-format="YYYY-MM-DD HH:mm:ss"
                    type="daterange"
                    range-separator="-"
                    start-placeholder="开始日期"
                    end-placeholder="结束日期"
                    :default-time="[new Date(2000, 1, 1, 0, 0, 0), new Date(2000, 1, 1, 23, 59, 59)]"
                  ></el-date-picker>
                </el-form-item>
                <el-form-item label="服务商" prop="service">
                  <el-input v-model="queryParams.service" placeholder="请输入服务商" clearable @keyup.enter="handleQuery" />
                </el-form-item>
              </template>
            </ListFilterActions>
          </el-form>
      </SurfaceCard>
    </transition>

    <SurfaceCard class="table-card">
      <PageHeader title="视频管理" :total="total">
        <template #actions>
          <el-row class="list-toolbar">
            <el-col :span="1.5">
              <el-button v-hasPermi="['system:oss:upload']" type="primary" plain icon="Upload" @click="handleVideoUpload">上传视频</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button v-hasPermi="['system:oss:remove']" type="danger" plain icon="Delete" :disabled="multiple" @click="handleDelete()">
                删除
              </el-button>
            </el-col>
            <!-- <el-col :span="1.5">
              <el-button
                v-hasPermi="['system:video:edit']"
                :type="previewListResource ? 'danger' : 'warning'"
                plain
                @click="handlePreviewListResource(!previewListResource)"
                >视频预览 : {{ previewListResource ? '禁用' : '启用' }}</el-button
              >
            </el-col> -->
            <el-col :span="1.5">
              <el-button v-hasPermi="['system:ossConfig:list']" icon="Operation" @click="handleVideoConfig">存储配置</el-button>
            </el-col>
            <right-toolbar v-model:show-search="showSearch" @query-table="getList"></right-toolbar>
          </el-row>
        </template>
      </PageHeader>

      <el-table
        v-if="showTable"
        v-loading="loading"
        :data="videoList"
        border
        :header-cell-class-name="handleHeaderClass"
        @selection-change="handleSelectionChange"
        @header-click="handleHeaderCLick"
      >
        <el-table-column type="selection" width="55" align="center" />
        <el-table-column v-if="false" label="视频存储主键" align="center" prop="ossId" />
        <el-table-column label="视频名称" align="center" prop="fileName" />
        <el-table-column label="原名" align="center" prop="originalName" />
        <el-table-column label="视频格式" align="center" prop="fileSuffix" />
        <!-- <el-table-column label="视频预览" align="center" prop="url" width="200">
          <template #default="scope">
            <div v-if="previewListResource && checkVideoSuffix(scope.row.fileSuffix)" class="video-preview">
              <video 
                :src="scope.row.url" 
                controls 
                preload="metadata"
                style="width: 160px; height: 90px; object-fit: cover;"
              >
                您的浏览器不支持视频播放
              </video>
            </div>
            <span v-if="!checkVideoSuffix(scope.row.fileSuffix) || !previewListResource" v-text="scope.row.url" />
          </template>
        </el-table-column> -->
        <el-table-column label="文件大小" align="center" prop="size" />
        <el-table-column label="创建时间" align="center" prop="createTime" width="180" sortable="custom">
          <template #default="scope">
            <span>{{ proxy.parseTime(scope.row.createTime, '{y}-{m}-{d}') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="上传人" align="center" prop="createByName" />
        <el-table-column label="服务商" align="center" prop="service" sortable="custom" />
        <el-table-column label="操作" align="center" class-name="small-padding fixed-width">
          <template #default="scope">
            <el-tooltip content="预览" placement="top">
              <el-button v-hasPermi="['system:oss:query']" link type="primary" icon="View" @click="handlePreview(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="复制嵌入链接" placement="top">
              <el-button v-hasPermi="['system:oss:query']" link type="primary" icon="CopyDocument" @click="handleCopyEmbedLink(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="下载" placement="top">
              <el-button v-hasPermi="['system:oss:download']" link type="primary" icon="Download" @click="handleDownload(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="删除" placement="top">
              <el-button v-hasPermi="['system:oss:remove']" link type="danger" icon="Delete" @click="handleDelete(scope.row)"></el-button>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>

      <pagination v-show="total > 0" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" :total="total" @pagination="getList" />
    </SurfaceCard>

    <!-- 上传视频对话框 -->
    <el-dialog v-model="dialog.visible" :title="dialog.title" width="500px" append-to-body>
      <el-form ref="videoFormRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="视频文件">
          <fileUpload 
            v-model="form.file" 
            :file-type="['mp4', 'avi', 'mov', 'wmv', 'flv', 'webm']"
            :file-size="500"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="cancel">取 消</el-button>
          <el-button :loading="buttonLoading" type="primary" @click="submitForm">确 定</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 视频预览对话框 -->
    <el-dialog v-model="previewDialog.visible" :title="previewDialog.title" width="800px" append-to-body>
      <div class="video-preview-container">
        <video 
          v-if="previewDialog.videoUrl"
          :src="previewDialog.videoUrl" 
          controls 
          style="width: 100%; max-height: 400px;"
        >
          您的浏览器不支持视频播放
        </video>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="previewDialog.visible = false">关 闭</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Video" lang="ts">
import ListFilterActions from '@/components/common/ListFilterActions.vue';
import PageHeader from '@/components/common/PageHeader.vue';
import SurfaceCard from '@/components/common/SurfaceCard.vue';
import { listOss, delOss } from '@/api/system/oss';
import { OssForm, OssQuery, OssVO } from '@/api/system/oss/types';

const router = useRouter();
const { proxy } = getCurrentInstance() as ComponentInternalInstance;

const videoList = ref<OssVO[]>([]);
const showTable = ref(true);
const buttonLoading = ref(false);
const loading = ref(true);
const showSearch = ref(true);
const ids = ref<Array<string | number>>([]);
const single = ref(true);
const multiple = ref(true);
const total = ref(0);
const previewListResource = ref(true);
const dateRangeCreateTime = ref<[DateModelType, DateModelType]>(['', '']);

const dialog = reactive<DialogOption>({
  visible: false,
  title: ''
});

const previewDialog = reactive({
  visible: false,
  title: '视频预览',
  videoUrl: ''
});

// 默认排序
const defaultSort = ref({ prop: 'createTime', order: 'ascending' });

const videoFormRef = ref<ElFormInstance>();
const queryFormRef = ref<ElFormInstance>();

const initFormData = {
  file: undefined
};

const data = reactive<PageData<OssForm, OssQuery>>({
  form: { ...initFormData },
  // 查询参数
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    fileName: '',
    originalName: '',
    fileSuffix: '',
    createTime: '',
    service: '',
    orderByColumn: defaultSort.value.prop,
    isAsc: defaultSort.value.order
  },
  rules: {
    file: [{ required: true, message: '视频文件不能为空', trigger: 'blur' }]
  }
});

const { queryParams, form, rules } = toRefs(data);

/** 查询视频存储列表 */
const getList = async () => {
  loading.value = true;
  const res = await proxy?.getConfigKey('sys.video.previewListResource');
  previewListResource.value = res?.data === undefined ? true : res.data === 'true';
  
  // 添加视频文件类型过滤参数
  const params = {
    ...proxy?.addDateRange(queryParams.value, dateRangeCreateTime.value, 'CreateTime'),
    fileType: 'video' // 后端过滤视频文件
  };
  
  const response = await listOss(params);
  videoList.value = response.rows;
  total.value = response.total;
  loading.value = false;
  showTable.value = true;
};

/** 检查是否为视频格式 */
function checkVideoSuffix(fileSuffix: string | string[]) {
  if (!fileSuffix) return false;
  
  // 支持多种格式：.mp4、mp4、MP4、.MP4
  const videoFormats = ['mp4', 'avi', 'mov', 'wmv', 'flv', 'webm', 'mkv', 'm4v', '3gp', 'mpeg', 'mpg'];
  const suffixArray = Array.isArray(fileSuffix) ? fileSuffix : [fileSuffix];
  
  return suffixArray.some((suffix) => {
    if (!suffix) return false;
    // 移除可能的点号并转为小写
    const cleanSuffix = suffix.replace(/^\./, '').toLowerCase();
    return videoFormats.includes(cleanSuffix);
  });
}

/** 取消按钮 */
function cancel() {
  dialog.visible = false;
  reset();
}

/** 表单重置 */
function reset() {
  form.value = { ...initFormData };
  videoFormRef.value?.resetFields();
}

/** 搜索按钮操作 */
function handleQuery() {
  queryParams.value.pageNum = 1;
  getList();
}

/** 重置按钮操作 */
function resetQuery() {
  showTable.value = false;
  dateRangeCreateTime.value = ['', ''];
  queryFormRef.value?.resetFields();
  queryParams.value.orderByColumn = defaultSort.value.prop;
  queryParams.value.isAsc = defaultSort.value.order;
  handleQuery();
}

/** 选择条数  */
function handleSelectionChange(selection: OssVO[]) {
  ids.value = selection.map((item) => item.ossId);
  single.value = selection.length != 1;
  multiple.value = !selection.length;
}

/** 设置列的排序为我们自定义的排序 */
const handleHeaderClass = ({ column }: any): any => {
  column.order = column.multiOrder;
};

/** 点击表头进行排序 */
const handleHeaderCLick = (column: any) => {
  if (column.sortable !== 'custom') {
    return;
  }
  switch (column.multiOrder) {
    case 'descending':
      column.multiOrder = 'ascending';
      break;
    case 'ascending':
      column.multiOrder = '';
      break;
    default:
      column.multiOrder = 'descending';
      break;
  }
  handleOrderChange(column.property, column.multiOrder);
};

const handleOrderChange = (prop: string, order: string) => {
  const orderByArr = queryParams.value.orderByColumn ? queryParams.value.orderByColumn.split(',') : [];
  const isAscArr = queryParams.value.isAsc ? queryParams.value.isAsc.split(',') : [];
  const propIndex = orderByArr.indexOf(prop);
  if (propIndex !== -1) {
    if (order) {
      //排序里已存在 只修改排序
      isAscArr[propIndex] = order;
    } else {
      //如果order为null 则删除排序字段和属性
      isAscArr.splice(propIndex, 1); //删除排序
      orderByArr.splice(propIndex, 1); //删除属性
    }
  } else {
    //排序里不存在则新增排序
    orderByArr.push(prop);
    isAscArr.push(order);
  }
  //合并排序
  queryParams.value.orderByColumn = orderByArr.join(',');
  queryParams.value.isAsc = isAscArr.join(',');
  getList();
};

/** 存储配置管理 */
const handleVideoConfig = () => {
  router.push('/system/oss-config/index');
};

/** 上传视频按钮操作 */
const handleVideoUpload = () => {
  reset();
  dialog.visible = true;
  dialog.title = '上传视频';
};

/** 提交表单 */
const submitForm = () => {
  dialog.visible = false;
  getList();
};

/** 视频预览 */
const handlePreview = (row: OssVO) => {
  previewDialog.videoUrl = row.url;
  previewDialog.visible = true;
};

/** 复制嵌入链接 */
const handleCopyEmbedLink = async (row: OssVO) => {
  try {
    // 构造iframe嵌入代码
    const embedCode = `<iframe src="${row.url}" scrolling="no" border="0" frameborder="no" framespacing="0" allowfullscreen="true"></iframe>`;
    
    // 复制到剪贴板
    await navigator.clipboard.writeText(embedCode);
    proxy?.$modal.msgSuccess('嵌入链接已复制到剪贴板');
  } catch (err) {
    // 降级方案：使用传统复制方法
    try {
      const embedCode = `<iframe src="${row.url}" scrolling="no" border="0" frameborder="no" framespacing="0" allowfullscreen="true"></iframe>`;
      const textArea = document.createElement('textarea');
      textArea.value = embedCode;
      document.body.appendChild(textArea);
      textArea.select();
      document.execCommand('copy');
      document.body.removeChild(textArea);
      proxy?.$modal.msgSuccess('嵌入链接已复制到剪贴板');
    } catch (fallbackErr) {
      console.error('复制失败:', fallbackErr);
      proxy?.$modal.msgError('复制失败，请手动复制');
    }
  }
};

/** 下载按钮操作 */
const handleDownload = (row: OssVO) => {
  proxy?.$download.oss(row.ossId);
};

/** 预览开关按钮  */
const handlePreviewListResource = async (preview: boolean) => {
  const text = preview ? '启用' : '停用';
  try {
    await proxy?.$modal.confirm('确认要"' + text + '""预览列表视频"配置吗?');
    await proxy?.updateConfigByKey('sys.video.previewListResource', preview);
    await getList();
    proxy?.$modal.msgSuccess(text + '成功');
  } catch {
    return;
  }
};

/** 删除按钮操作 */
const handleDelete = async (row?: OssVO) => {
  const ossIds = row?.ossId || ids.value;
  await proxy?.$modal.confirm('是否确认删除视频存储编号为"' + ossIds + '"的数据项?');
  loading.value = true;
  await delOss(ossIds).finally(() => (loading.value = false));
  await getList();
  proxy?.$modal.msgSuccess('删除成功');
};

onMounted(() => {
  getList();
});
</script>

<style scoped>
.video-preview-container {
  text-align: center;
  padding: 20px;
}

.video-preview {
  display: flex;
  justify-content: center;
  align-items: center;
}
</style>
