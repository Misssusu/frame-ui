<script setup lang="ts">
import { i18n } from '/@/i18n';

import { ref, shallowRef } from 'vue';
import type { UploadFile, UploadInstance } from 'element-plus';
import { importExpertPackage } from '/@/api/knowledge/aiExpert';
import type { AiExpert } from '/@/api/knowledge/aiExpert';
import { useMessage } from '/@/hooks/message';

const emit = defineEmits<{ imported: [kind: AiExpert['kind']] }>();
const visible = shallowRef(false);
const importing = shallowRef(false);
const file = shallowRef<File>();
const uploadRef = ref<UploadInstance>();
function open() {
	file.value = undefined;
	visible.value = true;
}
function selectFile(selected: UploadFile) {
	if (!selected.raw) return;
	if (!/\.(zip|tar\.gz|tgz)$/i.test(selected.raw.name) || selected.raw.size > 10 * 1024 * 1024) {
		useMessage().error(i18n.global.t('aiExpertUi.selectAZIPTarGzOrTgzFileNo'));
		uploadRef.value?.clearFiles();
		file.value = undefined;
		return;
	}
	file.value = selected.raw;
}
async function submit() {
	if (!file.value || importing.value) return;
	importing.value = true;
	try {
		const result = await importExpertPackage(file.value);
		useMessage().success(
			i18n.global.t('aiExpertUi.importedExpertsAndTeamsP0LinkedSkillsP1', { p0: result.data.expertCount, p1: result.data.skillCount })
		);
		visible.value = false;
		emit('imported', result.data.kind);
	} catch (error: unknown) {
		const message =
			error && typeof error === 'object' && 'msg' in error
				? String(error.msg)
				: error instanceof Error
				? error.message
				: i18n.global.t('aiExpertUi.importFailed');
		useMessage().error(message);
	} finally {
		importing.value = false;
	}
}
defineExpose({ open });
</script>

<template>
	<el-dialog
		v-model="visible"
		:title="$t('aiExpertUi.importWorkBuddyExpertPackage')"
		width="560px"
		destroy-on-close
		:close-on-click-modal="false"
		:show-close="!importing"
		:close-on-press-escape="!importing"
	>
		<el-upload
			ref="uploadRef"
			drag
			:auto-upload="false"
			:limit="1"
			accept=".zip,.tar.gz,.tgz"
			:disabled="importing"
			:on-change="selectFile"
			:on-remove="() => (file = undefined)"
		>
			<el-icon class="el-icon--upload"><UploadFilled /></el-icon>
			<div class="el-upload__text">
				{{ $t('aiExpertUi.dragTheArchiveHereOr') }}<em>{{ $t('aiExpertUi.clickToSelect') }}</em>
			</div>
			<template #tip
				><div class="el-upload__tip">{{ $t('aiExpertUi.supportsOriginalWorkBuddyExpertAndTeamArchivesZIPTar') }}</div></template
			>
		</el-upload>
		<template #footer>
			<el-button :disabled="importing" @click="visible = false">{{ $t('aiExpertUi.cancel') }}</el-button>
			<el-button type="primary" :loading="importing" :disabled="!file" @click="submit">{{ $t('aiExpertUi.uploadAndImport') }}</el-button>
		</template>
	</el-dialog>
</template>
