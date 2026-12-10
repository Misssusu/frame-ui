<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { Refresh, Search } from '@element-plus/icons-vue';
import type { AipptProjectStatusFilter } from '../core/projectManagement';

interface Props {
	loading: boolean;
}

interface Emits {
	search: [];
	reset: [];
	refresh: [];
}

defineProps<Props>();
const emit = defineEmits<Emits>();
const title = defineModel<string>('title', { required: true });
const status = defineModel<AipptProjectStatusFilter>('status', { required: true });
</script>

<template>
	<section
		class="flex shrink-0 items-center justify-between gap-4 border-b border-[var(--el-border-color-lighter)] py-5 max-lg:flex-col max-lg:items-stretch"
		:aria-label="t('aippt.projectFilters')"
	>
		<el-form
			class="flex min-w-0 flex-1 flex-wrap items-center gap-4 max-sm:flex-col max-sm:items-stretch"
			:inline="true"
			@submit.prevent="emit('search')"
		>
			<el-form-item class="!mb-0 !mr-0 w-full max-w-[360px] max-sm:max-w-none">
				<el-input
					v-model="title"
					clearable
					:placeholder="t('aippt.searchPresentationTitles')"
					maxlength="255"
					:prefix-icon="Search"
					@clear="emit('search')"
					@keyup.enter="emit('search')"
				/>
			</el-form-item>
			<div class="flex h-8 items-center gap-3">
				<el-radio-group v-model="status" class="!h-8" :aria-label="t('aippt.projectStatus')" @change="emit('search')">
					<el-radio-button value="ALL">{{ t('aippt.all') }}</el-radio-button>
					<el-radio-button value="DRAFT">{{ t('aippt.draft') }}</el-radio-button>
					<el-radio-button value="EDITABLE">{{ t('aippt.editable') }}</el-radio-button>
				</el-radio-group>
				<el-button v-if="title || status !== 'ALL'" class="!m-0 !h-8 !py-0" text @click="emit('reset')">{{ t('aippt.clearFilters') }}</el-button>
			</div>
		</el-form>
		<el-button class="max-lg:self-end" :icon="Refresh" :loading="loading" :aria-label="t('aippt.refreshProjectList')" @click="emit('refresh')">{{
			t('aippt.refresh')
		}}</el-button>
	</section>
</template>
