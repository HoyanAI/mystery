<template>
  <PageHeader :title="project?.projectName || '项目详情'" :subtitle="project?.status === '1' ? '已归档' : undefined">
    <template #actions>
      <el-button icon="ArrowLeft" @click="$emit('back')">返回项目列表</el-button>
    </template>
  </PageHeader>
  <el-skeleton v-if="loading" animated :rows="4" />
  <el-empty v-else-if="!project || !tabs.length" description="项目不存在或没有查看权限" />
  <template v-else>
    <el-tabs :model-value="tab" @tab-change="switchTab">
      <el-tab-pane v-for="item in tabs" :key="item.name" :name="item.name" :label="item.label" />
    </el-tabs>
    <Questionnaires v-if="tab === 'questionnaires'" :project="project" />
    <Rounds v-else-if="tab === 'rounds'" :project="project">
      <template #actions="{ round }">
        <el-button v-if="round.status !== 'draft'" v-hasPermi="['gs:task:list']" link type="primary" @click="openRound(round, 'tasks')">
          任务进度
        </el-button>
        <el-button v-if="round.status === 'running'" v-hasPermi="['gs:dispatch:list']" link type="primary" @click="openRound(round, 'dispatch')">
          派店
        </el-button>
      </template>
    </Rounds>
    <el-drawer v-model="visible" size="94%" append-to-body destroy-on-close :title="drawerTitle">
      <template v-if="selected">
        <Tasks v-if="section === 'tasks'" :key="selected.roundId" :round="selected" />
        <Dispatch v-else :key="selected.roundId" :round="selected" />
      </template>
    </el-drawer>
  </template>
</template>

<script setup lang="ts">
import { defineAsyncComponent } from 'vue';
import PageHeader from '@/components/common/PageHeader.vue';
import { getProject, listProject } from '@/api/gs/project';
import type { RoundVO } from '@/api/gs/round/types';
import type { ProjectVO } from '@/api/gs/project/types';
import { checkPermi } from '@/utils/permission';

const Questionnaires = defineAsyncComponent(() => import('../questionnaire/index.vue'));
const Rounds = defineAsyncComponent(() => import('../round/index.vue'));
const Tasks = defineAsyncComponent(() => import('../task/index.vue'));
const Dispatch = defineAsyncComponent(() => import('../dispatch/index.vue'));
const props = defineProps<{ projectId: string; initialProject?: ProjectVO }>();
defineEmits<{ back: [] }>();
const route = useRoute();
const router = useRouter();
const project = ref(props.initialProject);
const loading = ref(!project.value);
const tabs = computed(() => [
  { name: 'questionnaires', label: '问卷管理', permission: 'gs:questionnaire:list' },
  { name: 'rounds', label: '轮次与任务', permission: 'gs:round:list' }
].filter((item) => checkPermi([item.permission])));
const tab = computed(() => tabs.value.find((item) => item.name === route.query.tab)?.name ?? tabs.value[0]?.name);

const visible = ref(false);
const selected = ref<RoundVO>();
const section = ref<'tasks' | 'dispatch'>('tasks');
const drawerTitle = computed(() =>
  [project.value?.projectName, selected.value?.roundName, section.value === 'tasks' ? '任务进度' : '派店'].join(' / ')
);

function openRound(round: RoundVO, target: 'tasks' | 'dispatch') {
  selected.value = round;
  section.value = target;
  visible.value = true;
}

function switchTab(name: string | number) {
  router.replace({ query: { projectId: props.projectId, tab: String(name) } });
}

// 从设计器返回或刷新时重新核对项目。只有列表权限时，仍可从原列表恢复。
let disposed = false;
onBeforeUnmount(() => { disposed = true; });
onMounted(async () => {
  if (project.value) return;
  try {
    if (!tabs.value.length || !/^[0-9]{1,19}$/.test(props.projectId)) return;
    if (checkPermi(['gs:project:query'])) {
      project.value = (await getProject(props.projectId)).data;
      return;
    }
    for (let pageNum = 1; !disposed; pageNum++) {
      const { rows, total } = await listProject({ pageNum, pageSize: 100 });
      project.value = rows.find((row) => String(row.projectId) === props.projectId);
      if (project.value || !rows.length || pageNum * 100 >= total) break;
    }
  } finally {
    loading.value = false;
  }
});
</script>
