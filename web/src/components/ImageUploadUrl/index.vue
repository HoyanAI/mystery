<template>
  <div class="component-upload-image">
    <el-upload
      ref="imageUploadRef"
      :multiple="false"
      :action="uploadImgUrl"
      list-type="picture-card"
      :on-success="handleUploadSuccess"
      :before-upload="handleBeforeUpload"
      :limit="limit"
      :accept="fileAccept"
      :on-error="handleUploadError"
      :on-exceed="handleExceed"
      :before-remove="handleDelete"
      :show-file-list="true"
      :headers="headers"
      :file-list="fileList"
      :on-preview="handlePictureCardPreview"
      :class="{ hide: fileList.length >= limit }"
    >
      <el-icon class="avatar-uploader-icon">
        <plus />
      </el-icon>
    </el-upload>
    <!-- 上传提示 -->
    <div v-if="showTip" class="el-upload__tip">   
      <template v-if="fileSize">
      <b style="color: var(--text-secondary)">{{ fileSize }}MB</b> is limited.
      </template>
      <template v-if="fileType">
        Supported format: <b style="color: var(--text-secondary)">{{ fileType.join('/') }}</b>
      </template> 
    </div>
    <el-dialog v-model="dialogVisible" title="Preview" width="800px" append-to-body>
      <img :src="dialogImageUrl" style="display: block; max-width: 100%; margin: 0 auto" />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { propTypes } from '@/utils/propTypes';
import { globalHeaders } from '@/utils/request';
import { compressAccurately } from 'image-conversion';

const props = defineProps({
  modelValue: {
    type: [String, Array],
    default: () => ''
  },
  // 图片数量限制 - 默认改为1个
  limit: propTypes.number.def(1),
  // 大小限制(MB)
  fileSize: propTypes.number.def(50),
  // 文件类型, 例如['png', 'jpg', 'jpeg']
  fileType: propTypes.array.def(['png', 'jpg', 'jpeg']),
  // 是否显示提示
  isShowTip: {
    type: Boolean,
    default: true
  },
  // 是否支持压缩，默认否
  compressSupport: {
    type: Boolean,
    default: false
  },
  // 压缩目标大小，单位KB。默认300KB以上文件才压缩，并压缩至300KB以内
  compressTargetSize: propTypes.number.def(300)
});

const { proxy } = getCurrentInstance() as ComponentInternalInstance;
const emit = defineEmits(['update:modelValue']);
const number = ref(0);
const uploadList = ref<any[]>([]);
const dialogImageUrl = ref('');
const dialogVisible = ref(false);

const baseUrl = import.meta.env.VITE_APP_BASE_API;
const uploadImgUrl = ref(baseUrl + '/resource/oss/upload'); // 上传的图片服务器地址
const headers = ref(globalHeaders());

const fileList = ref<any[]>([]);
const showTip = computed(() => props.isShowTip && (props.fileType || props.fileSize));

const imageUploadRef = ref<ElUploadInstance>();

// 监听 fileType 变化，更新 fileAccept
const fileAccept = computed(() => props.fileType.map((type) => `.${type}`).join(','));

// 监听modelValue变化，处理URL格式的数据回显
watch(
  () => props.modelValue,
  (val: string | string[]) => {
    if (val) {
      let url = '';
      
      // 处理不同格式的输入，只取第一个URL
      if (Array.isArray(val)) {
        url = val.find(u => u && u.trim()) || '';
      } else if (typeof val === 'string' && val.trim()) {
        // 如果是逗号分割的字符串，只取第一个
        url = val.split(',')[0].trim();
      }
      
      // 转换为文件列表格式，只包含一个文件
      if (url) {
        fileList.value = [{
          name: 'cover_image', // 固定名称
          url: url,
          uid: Date.now(), // 唯一标识
          status: 'success' // 必需：缺失时 picture-card 不会用 url 渲染缩略图
        }];
      } else {
        fileList.value = [];
      }
    } else {
      fileList.value = [];
    }
  },
  { deep: true, immediate: true }
);

/** 上传前loading加载 */
const handleBeforeUpload = (file: any) => {
  let isImg = false;
  if (props.fileType.length) {
    let fileExtension = '';
    if (file.name.lastIndexOf('.') > -1) {
      fileExtension = file.name.slice(file.name.lastIndexOf('.') + 1);
    }
    isImg = props.fileType.some((type: any) => {
      if (file.type.indexOf(type) > -1) return true;
      if (fileExtension && fileExtension.indexOf(type) > -1) return true;
      return false;
    });
  } else {
    isImg = file.type.indexOf('image') > -1;
  }
  if (!isImg) {
    proxy?.$modal.msgError(`Incorrect file format, please upload ${props.fileType.join('/')} image format files!`);
    return false;
  }
  if (file.name.includes(',')) {
    proxy?.$modal.msgError('Incorrect file name, cannot contain commas!');
    return false;
  }
  if (props.fileSize) {
    const isLt = file.size / 1024 / 1024 < props.fileSize;
    if (!isLt) {
      proxy?.$modal.msgError(`Upload image size cannot exceed ${props.fileSize} MB!`);
      return false;
    }
  }

  //压缩图片，开启压缩并且大于指定的压缩大小时才压缩
  if (props.compressSupport && file.size / 1024 > props.compressTargetSize) {
    proxy?.$modal.loading('Uploading image, please wait...');
    number.value++;
    return compressAccurately(file, props.compressTargetSize);
  } else {
    proxy?.$modal.loading('Uploading image, please wait...');
    number.value++;
  }
};

// 文件个数超出
const handleExceed = () => {
  proxy?.$modal.msgError(`Number of uploaded files cannot exceed ${props.limit}!`);
};

// 上传成功回调
const handleUploadSuccess = (res: any, file: UploadFile) => {
  if (res.code === 200) {
    // 清空现有的上传列表，确保只有一个图片
    uploadList.value = [{
      name: res.data.fileName,
      url: res.data.url,
      uid: Date.now(),
      status: 'success'
    }];
    uploadedSuccessfully();
  } else {
    number.value--;
    proxy?.$modal.closeLoading();
    proxy?.$modal.msgError(res.msg);
    imageUploadRef.value?.handleRemove(file);
    uploadedSuccessfully();
  }
};

// 删除图片
const handleDelete = (file: UploadFile): boolean => {
  const findex = fileList.value.findIndex((f) => f.name === file.name || f.uid === file.uid);
  if (findex > -1) {
    fileList.value.splice(findex, 1);
    emit('update:modelValue', listToString(fileList.value));
    return false;
  }
  return true;
};

// 上传结束处理
const uploadedSuccessfully = () => {
  if (number.value > 0 && uploadList.value.length === number.value) {
    // 直接替换为新上传的图片，不保留原有图片
    fileList.value = uploadList.value;
    uploadList.value = [];
    number.value = 0;
    emit('update:modelValue', listToString(fileList.value));
    proxy?.$modal.closeLoading();
  }
};

// 上传失败
const handleUploadError = () => {
  proxy?.$modal.msgError('Failed to upload image');
  proxy?.$modal.closeLoading();
};

// 预览
const handlePictureCardPreview = (file: any) => {
  dialogImageUrl.value = file.url;
  dialogVisible.value = true;
};

// 将文件列表转换为URL字符串 - 只返回第一个URL
const listToString = (list: any[]) => {
  const validUrls = list.filter(item => item.url && item.url.indexOf('blob:') !== 0);
  // 只返回第一个有效的URL，不使用分隔符
  return validUrls.length > 0 ? validUrls[0].url : '';
};
</script>

<style lang="scss" scoped>
// .el-upload--picture-card 控制加号部分
:deep(.hide .el-upload--picture-card) {
  display: none;
}
</style> 