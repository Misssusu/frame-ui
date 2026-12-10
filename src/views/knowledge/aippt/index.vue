<script setup lang="ts" name="AipptProjectList">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, watch } from 'vue';
import { useRoute } from 'vue-router';
import { Plus } from '@element-plus/icons-vue';
import ProjectCard from './components/ProjectCard.vue';
import ProjectEmpty from './components/ProjectEmpty.vue';
import ProjectToolbar from './components/ProjectToolbar.vue';
import { useAipptProjects } from './composables/useAipptProjects';
import { isPreviewMode } from '../utils/previewMock';

const {
	projects,
	loading,
	filters,
	pagination: page,
	copyingIds,
	deletingIds,
	canAdd,
	canEdit,
	canDelete,
	loadProjects,
	search,
	reset,
	changeSize,
	changePage,
	createProject,
	openProject,
	copyProject,
	deleteProject,
	downloadProject,
} = useAipptProjects();

const route = useRoute();
const isProjectListRoute = computed(() => route.path === '/knowledge/aippt/index');

watch(
	isProjectListRoute,
	(isProjectList) => {
		if (isProjectList) void loadProjects();
	},
	{ immediate: true }
);
</script>

<template>
	<router-view v-if="!isProjectListRoute" />
	<div v-else class="layout-padding">
		<div class="layout-padding-auto layout-padding-view box-border flex min-h-0 w-full flex-col overflow-hidden !p-6 max-sm:!p-4">
			<header class="flex shrink-0 items-center justify-between gap-4 border-b border-[var(--el-border-color-lighter)] pb-5">
				<div class="flex items-baseline min-w-0 gap-3">
					<h1 class="m-0 truncate text-2xl font-semibold leading-8 text-[var(--el-text-color-primary)]">{{ t('aippt.aiPresentations') }}</h1>
					<el-tag v-if="isPreviewMode" type="warning" effect="plain">{{ t('aippt.demoMode') }}</el-tag>
					<span class="shrink-0 text-sm text-[var(--el-text-color-placeholder)]">{{ t('aippt.presentationCount', { count: page.total }) }}</span>
				</div>
				<el-button v-if="canAdd" :icon="Plus" type="primary" @click="createProject">{{ t('aippt.createPresentation') }}</el-button>
			</header>
			<p v-if="isPreviewMode" class="mb-0 mt-3 text-xs text-[var(--el-text-color-secondary)]">
				{{ t('aippt.sampleProjectsAreSavedOnlyInThisBrowserSession') }}
			</p>

			<ProjectToolbar
				v-model:title="filters.title"
				v-model:status="filters.status"
				:loading="loading"
				@search="search"
				@reset="reset"
				@refresh="loadProjects"
			/>

			<main v-loading="loading" class="flex-1 min-h-0 pt-5 overflow-y-auto" aria-live="polite">
				<div v-if="projects.length" class="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
					<ProjectCard
						v-for="project in projects"
						:key="project.id"
						:project="project"
						:can-edit="canEdit"
						:can-copy="canAdd"
						:can-delete="canDelete"
						:copying="copyingIds.has(String(project.id))"
						:deleting="deletingIds.has(String(project.id))"
						@open="openProject"
						@copy="copyProject"
						@delete="deleteProject"
						@download="downloadProject"
					/>
				</div>
				<ProjectEmpty v-else-if="!loading" :can-create="canAdd" @create="createProject" />
			</main>

			<footer v-if="page.total > 0" class="mt-6 flex shrink-0 justify-center border-t border-[var(--el-border-color-lighter)] pt-5">
				<pagination
					:current="page.current"
					:size="page.size"
					:total="page.total"
					:page-sizes="page.pageSizes"
					@size-change="changeSize"
					@current-change="changePage"
				/>
			</footer>
		</div>
	</div>
</template>
