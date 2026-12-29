<template>
  <div class="submission-history">
    <el-skeleton v-if="loading" animated :rows="3" />
    <template v-else-if="loadFailed">
      <el-alert title="提交历史加载失败" type="error" :closable="false" />
      <el-button class="mt-2" @click="load">重新加载</el-button>
    </template>
    <el-empty v-else-if="!selected" description="暂无正式提交" />
    <template v-else>
      <el-form-item label="访问员与提交次数">
        <el-select v-model="selectedKey" filterable>
          <el-option-group v-for="group in visitors" :key="group.id" :label="group.label">
            <el-option v-for="version in group.versions" :key="keyOf(version)" :label="versionLabel(version)" :value="keyOf(version)" />
          </el-option-group>
        </el-select>
      </el-form-item>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="访问员">{{ visitorLabel(selected) }}</el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ formattedTime(selected.submittedAt) || '未记录' }}</el-descriptions-item>
        <el-descriptions-item v-if="selected.returnedAt" label="退回访问员的时间">{{ formattedTime(selected.returnedAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="selected.returnReason" label="退回访问员的原因">
          <span class="original-value">{{ selected.returnReason }}</span>
        </el-descriptions-item>
      </el-descriptions>
      <el-alert v-if="!selected.available" class="mt-3" title="该次未留存原文" type="info" :closable="false" />
      <el-empty v-else-if="!questions.length" description="该次没有保存答案或附件" />
      <dl v-else class="submission-answers">
        <div
          v-for="question in questions"
          :key="question.key"
          class="submission-answer"
          :class="{ 'focused-question': question.key === focusQuestionKey }"
        >
          <dt>{{ question.title }}</dt>
          <dd>
            <div v-if="question.answer" class="original-value">{{ originalValue(question.answer) }}</div>
            <div v-for="attachment in question.attachments" :key="attachment.attachmentId" class="submission-file">
              <div>{{ attachment.fileName }}</div>
              <span v-if="attachment.cleared">附件已清理（超过保存期限）</span>
              <span v-else-if="!attachment.previewUrl">暂无法预览</span>
              <template v-else>
                <template v-if="previews[String(attachment.attachmentId)]">
                  <el-image
                    v-if="mediaKind(attachment.contentType) === 'image'"
                    :src="previews[String(attachment.attachmentId)]"
                    :alt="attachment.fileName"
                    :preview-src-list="[previews[String(attachment.attachmentId)]]"
                    preview-teleported
                    fit="cover"
                    class="submission-photo"
                    @error="previewFailed(attachment)"
                  />
                  <audio
                    v-else-if="mediaKind(attachment.contentType) === 'audio'"
                    :src="previews[String(attachment.attachmentId)]"
                    controls
                    preload="none"
                    @error="previewFailed(attachment)"
                  />
                  <video
                    v-else-if="mediaKind(attachment.contentType) === 'video'"
                    :src="previews[String(attachment.attachmentId)]"
                    controls
                    preload="none"
                    @error="previewFailed(attachment)"
                  />
                  <a
                    v-else
                    :href="previews[String(attachment.attachmentId)]"
                    :download="attachment.fileName"
                    target="_blank"
                    rel="noopener noreferrer"
                    >打开附件</a
                  >
                </template>
                <template v-else>
                  <el-button link type="primary" :loading="previewLoading[String(attachment.attachmentId)]" @click="preview(attachment)">
                    {{ previewErrors[String(attachment.attachmentId)] ? '重新预览' : '预览附件' }}
                  </el-button>
                  <template v-if="previewErrors[String(attachment.attachmentId)]">
                    <span>附件预览失败</span>
                    <el-button link type="primary" @click="load">重新加载提交历史</el-button>
                  </template>
                </template>
              </template>
            </div>
          </dd>
        </div>
      </dl>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, getCurrentInstance, onBeforeUnmount, reactive, ref, watch } from 'vue';
import { fetchAttachmentBlob, listReviewSubmissions } from '@/api/gs/review';
import type { ReviewSubmission, ReviewSubmissionAnswer, ReviewSubmissionAttachment } from '@/api/gs/review/types';
import { answerText, mediaKind, needsAuthFetch } from '../review';

const props = defineProps<{ taskId: string | number; focusQuestionKey?: string }>();
const { proxy } = getCurrentInstance()!;
const loading = ref(false);
const loadFailed = ref(false);
const versions = ref<ReviewSubmission[]>([]);
const selectedKey = ref('');

const formattedTime = (value?: string | null) => (value ? proxy?.parseTime(value) : '');
const keyOf = (version: ReviewSubmission) => `${version.sheetId}:${version.submitNo}`;
const visitorLabel = (version: ReviewSubmission) => version.visitorName || `访问员 ${version.visitorId}`;
const versionLabel = (version: ReviewSubmission) => {
  const time = formattedTime(version.submittedAt);
  return `第 ${version.submitNo} 次提交${time ? ' · ' + time : ''}`;
};
const selected = computed(() => versions.value.find((version) => keyOf(version) === selectedKey.value));
const visitors = computed(() => {
  const groups = new Map<string, { id: string; label: string; versions: ReviewSubmission[] }>();
  for (const version of versions.value) {
    const id = String(version.visitorId);
    const group = groups.get(id) ?? { id, label: visitorLabel(version), versions: [] };
    group.versions.push(version);
    groups.set(id, group);
  }
  return [...groups.values()];
});

interface SubmissionQuestion {
  key: string;
  title: string;
  answer?: ReviewSubmissionAnswer;
  attachments: ReviewSubmissionAttachment[];
}

const questions = computed(() => {
  const rows = new Map<string, SubmissionQuestion>();
  for (const answer of selected.value?.answers ?? []) {
    rows.set(answer.questionKey, { key: answer.questionKey, title: answer.title || answer.questionKey, answer, attachments: [] });
  }
  for (const attachment of selected.value?.attachments ?? []) {
    const key = attachment.questionKey;
    const row: SubmissionQuestion = rows.get(key) ?? { key, title: key, attachments: [] };
    row.attachments.push(attachment);
    rows.set(key, row);
  }
  const list = [...rows.values()];
  if (!props.focusQuestionKey) return list;
  return list.sort((a, b) => Number(b.key === props.focusQuestionKey) - Number(a.key === props.focusQuestionKey));
});
const originalValue = (answer: ReviewSubmissionAnswer) =>
  answerText({ kind: answer.kind ?? '', options: answer.options, maxRating: answer.maxRating }, answer.value);

let loadId = 0;
let previewId = 0;
const previews = reactive<Record<string, string>>({});
const previewLoading = reactive<Record<string, boolean>>({});
const previewErrors = reactive<Record<string, boolean>>({});
const clearPreviews = () => {
  previewId++;
  for (const [id, url] of Object.entries(previews)) {
    if (url.startsWith('blob:')) URL.revokeObjectURL(url);
    delete previews[id];
  }
  for (const id of Object.keys(previewLoading)) delete previewLoading[id];
  for (const id of Object.keys(previewErrors)) delete previewErrors[id];
};

const load = async () => {
  const current = ++loadId;
  loading.value = true;
  loadFailed.value = false;
  versions.value = [];
  const previous = selectedKey.value;
  selectedKey.value = '';
  try {
    const { data } = await listReviewSubmissions(props.taskId);
    if (current !== loadId) return;
    versions.value = [...data].sort((a, b) => (b.submittedAt ?? '').localeCompare(a.submittedAt ?? '') || b.submitNo - a.submitNo);
    if (versions.value.some((version) => keyOf(version) === previous)) selectedKey.value = previous;
    else if (versions.value.length) {
      const previousVersion = props.focusQuestionKey
        ? versions.value
            .slice(1)
            .find(
              (version) =>
                version.available &&
                (version.answers.some((answer) => answer.questionKey === props.focusQuestionKey) ||
                  version.attachments.some((attachment) => attachment.questionKey === props.focusQuestionKey))
            )
        : undefined;
      selectedKey.value = keyOf(previousVersion ?? versions.value[0]);
    }
  } catch {
    if (current === loadId) loadFailed.value = true;
  } finally {
    if (current === loadId) loading.value = false;
  }
};

const previewFailed = (attachment: ReviewSubmissionAttachment) => {
  const id = String(attachment.attachmentId);
  if (previews[id]?.startsWith('blob:')) URL.revokeObjectURL(previews[id]);
  delete previews[id];
  previewErrors[id] = true;
};

const preview = async (attachment: ReviewSubmissionAttachment) => {
  const url = attachment.previewUrl;
  if (attachment.cleared || !url) return;
  const id = String(attachment.attachmentId);
  if (!needsAuthFetch(url)) {
    previews[id] = url;
    return;
  }
  const generation = previewId;
  previewLoading[id] = true;
  previewErrors[id] = false;
  try {
    const blob = await fetchAttachmentBlob(url, true);
    if (generation === previewId) previews[id] = URL.createObjectURL(blob);
  } catch {
    if (generation === previewId) previewFailed(attachment);
  } finally {
    if (generation === previewId) previewLoading[id] = false;
  }
};

watch(selectedKey, clearPreviews, { flush: 'sync' });
watch(() => props.taskId, load, { immediate: true });
onBeforeUnmount(() => {
  loadId++;
  clearPreviews();
});
</script>

<style scoped>
.submission-history {
  max-height: 65vh;
  overflow: auto;
  padding: 2px 12px 2px 2px;
}
.submission-answers {
  margin-block: 12px 0;
}
.submission-answer {
  padding-block: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.submission-answer dt {
  margin-bottom: 4px;
  font-weight: 600;
}
.submission-answer dd {
  margin: 0;
}
.original-value {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.submission-file {
  margin-top: 8px;
}
.submission-photo,
.submission-file video {
  max-width: 240px;
  max-height: 160px;
}
.focused-question {
  background: var(--el-color-primary-light-9);
}
</style>
