<template>
  <div v-loading="state.loading" class="layout-navbars-breadcrumb-user-news">
    <div class="head-box">
      <div class="head-box-title">通知公告</div>
      <div class="head-box-btn" @click="readAll">全部已读</div>
    </div>
    <div v-loading="state.loading" class="content-box">
      <template v-if="newsList.length > 0">
        <div v-for="(v, k) in newsList" :key="k" class="content-box-item" @click="onNewsClick(k)">
          <div class="item-conten">
            <div>{{ v.message }}</div>
            <div class="content-box-msg"></div>
            <div class="content-box-time">{{ v.time }}</div>
          </div>
          <!-- 已读/未读 -->
          <span v-if="v.read" class="el-tag el-tag--success el-tag--mini read">已读</span>
          <span v-else class="el-tag el-tag--danger el-tag--mini read">未读</span>
        </div>
      </template>
      <el-empty v-else :description="'消息为空'"></el-empty>
    </div>
    <div v-if="newsList.length > 0" class="foot-box" @click="onGoToGiteeClick">前往gitee</div>
  </div>
</template>

<script setup lang="ts" name="layoutBreadcrumbUserNews">
import { useNoticeStore } from '@/store/modules/notice';

const noticeStore = useNoticeStore();
const { readAll } = useNoticeStore();

// 定义变量内容
const state = reactive({
  loading: false
});
const newsList = ref([]) as any;

/**
 * 初始化数据
 * @returns
 */
const getTableData = async () => {
  state.loading = true;
  newsList.value = noticeStore.state.notices;
  state.loading = false;
};

//点击消息，写入已读
const onNewsClick = (item: any) => {
  newsList.value[item].read = true;
  //并且写入pinia
  noticeStore.state.notices = newsList.value;
};

// 前往通知中心点击
const onGoToGiteeClick = () => {
  window.open('https://gitee.com/dromara/RuoYi-Vue-Plus/tree/5.X/');
};

onMounted(() => {
  nextTick(() => {
    getTableData();
  });
});
</script>

<style lang="scss" scoped>
.layout-navbars-breadcrumb-user-news {
  font-family: var(--font-sans);
  background: var(--surface-container-lowest);
  border-radius: var(--radius-md);

  .head-box {
    display: flex;
    box-sizing: border-box;
    color: var(--text-primary);
    justify-content: space-between;
    height: 40px;
    align-items: center;
    box-shadow: var(--elev-1);
    padding: 0 var(--space-1);

    .head-box-title {
      font-size: 14px;
      font-weight: 600;
    }

    .head-box-btn {
      color: var(--text-secondary);
      font-size: 13px;
      cursor: pointer;
      transition: color 0.2s;
      &:hover {
        color: var(--el-color-primary);
      }
    }
  }
  .content-box {
    height: 300px;
    overflow: auto;
    font-size: 13px;
    padding: 0 var(--space-1);

    .content-box-item {
      padding: var(--space-3) 0;
      display: flex;
      border-radius: var(--radius-sm);
      transition: background 0.2s;

      &:hover {
        background: var(--surface-container-low);
      }

      &:last-of-type {
        padding-bottom: var(--space-3);
      }

      .content-box-msg {
        color: var(--text-secondary);
        margin-top: 5px;
        margin-bottom: 5px;
      }
      .content-box-time {
        color: var(--text-muted);
      }
      .item-conten {
        width: 100%;
        display: flex;
        flex-direction: column;
        color: var(--text-primary);
      }
    }
  }
  .foot-box {
    height: 40px;
    color: var(--text-secondary);
    font-size: 13px;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    box-shadow: var(--elev-1);
    border-radius: 0 0 var(--radius-md) var(--radius-md);
    transition: color 0.2s;

    &:hover {
      color: var(--el-color-primary);
    }
  }
  :deep(.el-empty__description p) {
    font-size: 13px;
    color: var(--text-muted);
  }
  :deep(.el-tag) {
    border-radius: var(--radius-full);
  }
}
</style>
