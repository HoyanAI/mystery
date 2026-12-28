<template>
  <div class="app-container">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>简单文件上传测试</span>
        </div>
      </template>
      
      <el-upload
        ref="uploadRef"
        class="upload-demo"
        :action="uploadUrl"
        :headers="headers"
        :on-success="handleSuccess"
        :on-error="handleError"
        :on-progress="handleProgress"
        :before-upload="beforeUpload"
        :show-file-list="true"
        drag
        multiple
      >
        <el-icon class="el-icon--upload"><upload-filled /></el-icon>
        <div class="el-upload__text">
          将文件拖到此处，或<em>点击上传</em>
        </div>
        <template #tip>
          <div class="el-upload__tip">
            支持大文件上传，单个文件最大500MB
          </div>
        </template>
      </el-upload>

      <el-divider>上传进度</el-divider>
      
      <el-progress 
        v-if="showProgress" 
        :percentage="uploadProgress" 
        :status="progressStatus"
        :stroke-width="8"
      />

      <el-divider>上传结果</el-divider>
      
      <el-table :data="uploadResults" style="width: 100%">
        <el-table-column prop="fileName" label="文件名" width="200" />
        <el-table-column prop="size" label="文件大小" width="120">
          <template #default="scope">
            {{ formatFileSize(scope.row.size) }}
          </template>
        </el-table-column>
        <el-table-column prop="url" label="访问地址">
          <template #default="scope">
            <el-link :href="scope.row.url" target="_blank" type="primary">
              {{ scope.row.url }}
            </el-link>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="scope">
            <el-button size="small" @click="copyUrl(scope.row.url)">
              复制链接
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup name="SimpleUpload">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { UploadFilled } from '@element-plus/icons-vue'
import { globalHeaders } from '@/utils/request'

const uploadRef = ref()
const uploadUrl = ref(import.meta.env.VITE_APP_BASE_API + '/simple-oss/stream-upload')
const headers = ref(globalHeaders())

const showProgress = ref(false)
const uploadProgress = ref(0)
const progressStatus = ref('')
const uploadResults = ref([])

// 上传前检查
const beforeUpload = (file) => {
  const maxSize = 500 * 1024 * 1024 // 500MB
  
  if (file.size > maxSize) {
    ElMessage.error('文件大小不能超过500MB')
    return false
  }
  
  showProgress.value = true
  uploadProgress.value = 0
  progressStatus.value = ''
  
  ElMessage.info(`开始上传文件: ${file.name}`)
  return true
}

// 上传进度
const handleProgress = (event, file, fileList) => {
  uploadProgress.value = Math.round(event.percent)
  progressStatus.value = uploadProgress.value === 100 ? 'success' : ''
}

// 上传成功
const handleSuccess = (response, file, fileList) => {
  showProgress.value = false
  
  if (response.code === 200) {
    ElMessage.success('文件上传成功')
    uploadResults.value.unshift(response.data)
  } else {
    ElMessage.error(response.msg || '上传失败')
  }
}

// 上传失败
const handleError = (error, file, fileList) => {
  showProgress.value = false
  progressStatus.value = 'exception'
  
  console.error('上传失败:', error)
  ElMessage.error('文件上传失败，请检查网络连接和服务器状态')
}

// 格式化文件大小
const formatFileSize = (bytes) => {
  if (bytes === 0) return '0 B'
  
  const k = 1024
  const sizes = ['B', 'KB', 'MB', 'GB']
  const i = Math.floor(Math.log(bytes) / Math.log(k))
  
  return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i]
}

// 复制链接
const copyUrl = async (url) => {
  try {
    await navigator.clipboard.writeText(url)
    ElMessage.success('链接已复制到剪贴板')
  } catch (err) {
    ElMessage.error('复制失败，请手动复制')
  }
}
</script>

<style scoped>
.upload-demo {
  margin-bottom: 20px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.el-upload__tip {
  color: var(--text-secondary);
  font-size: 12px;
  margin-top: 7px;
}
</style>
