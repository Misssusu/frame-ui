<script setup lang="ts" name="systemAiExpert">
import { ref } from 'vue';
import ExpertManagement from './ExpertManagement.vue';
import TemplateManagement from './TemplateManagement.vue';
import AiWorkBrandConfig from './AiWorkBrandConfig.vue';
import AiWorkRelease from './AiWorkRelease.vue';
const kind = ref<'agent' | 'team' | 'ppt' | 'poster' | 'brand' | 'release'>('agent');
</script>

<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view min-h-0">
			<el-tabs v-model="kind" class="shrink-0">
				<el-tab-pane :label="$t('aiExpertUi.expert')" name="agent" />
				<el-tab-pane :label="$t('aiExpertUi.expertTeam')" name="team" />
				<el-tab-pane :label="$t('aiExpertUi.pptTemplates')" name="ppt" />
				<el-tab-pane :label="$t('aiExpertUi.posterTemplates')" name="poster" />
				<el-tab-pane :label="$t('aiExpertUi.brand.title')" name="brand" />
				<el-tab-pane :label="$t('aiExpertUi.release.title')" name="release" />
			</el-tabs>
			<ExpertManagement v-if="kind === 'agent' || kind === 'team'" :kind="kind" @kind-change="kind = $event" />
			<AiWorkBrandConfig v-else-if="kind === 'brand'" />
			<AiWorkRelease v-else-if="kind === 'release'" />
			<TemplateManagement v-else :key="kind" :kind="kind" />
		</div>
	</div>
</template>
