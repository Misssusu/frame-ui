<script setup lang="ts">
import { i18n } from '/@/i18n';

import { reorderResourcePage } from './useResourceTableSort';
import { auth } from '/@/utils/authFunction';
import { computed, onMounted, ref, shallowRef, watch } from 'vue';
import type { AiExpert, ExpertSkillOption } from '/@/api/knowledge/aiExpert';
import { deleteExpert, listExperts, sortExperts } from '/@/api/knowledge/aiExpert';
import { listDesktopSkills } from '/@/api/knowledge/aiSkills';
import { useMessage, useMessageBox } from '/@/hooks/message';
import ExpertForm from './ExpertForm.vue';
import ExpertList from './ExpertList.vue';
import ExpertImport from './ExpertImport.vue';

const experts = shallowRef<AiExpert[]>([]);
const skills = shallowRef<ExpertSkillOption[]>([]);
const loadFailed = ref(false);
const loading = shallowRef(false);
const search = shallowRef('');
const props = defineProps<{ kind: AiExpert['kind'] }>();
const emit = defineEmits<{ kindChange: [kind: AiExpert['kind']] }>();
const kind = computed(() => props.kind);
const showSearch = shallowRef(true);
const current = shallowRef(1);
const size = shallowRef(10);
const query = shallowRef('');
const importRef = ref<InstanceType<typeof ExpertImport>>();
const sorting = ref(false);
const formRef = ref<InstanceType<typeof ExpertForm>>();
const items = computed(() => experts.value.filter((item) => item.kind === kind.value && `${item.name} ${item.description}`.includes(query.value)));
const pageItems = computed(() => items.value.slice((current.value - 1) * size.value, current.value * size.value));
watch([() => items.value.length, size], ([total, pageSize]) => {
	current.value = Math.min(current.value, Math.max(1, Math.ceil(total / pageSize)));
});
watch(kind, () => {
	search.value = '';
	query.value = '';
	current.value = 1;
});
const sortDisabled = computed(
	() => loading.value || sorting.value || loadFailed.value || Boolean(query.value.trim()) || !auth('knowledge_aiExpert_edit')
);
async function saveSort(pageIds: string[]) {
	if (sortDisabled.value) return;
	const previous = experts.value;
	const resourceKind = kind.value;
	const category = previous.filter((item) => item.kind === resourceKind);
	let ordered: AiExpert[];
	try {
		ordered = reorderResourcePage(category, pageIds, (item) => item.expertId);
	} catch (error) {
		useMessage().error(errorMessage(error, i18n.global.t('aiExpertUi.cannotReorder')));
		return;
	}
	const ids = ordered.flatMap((item) => (item.expertId ? [item.expertId] : []));
	if (ids.length !== category.length) return;
	let position = 0;
	experts.value = previous.map((item) => (item.kind === resourceKind ? ordered[position++] : item));
	sorting.value = true;
	try {
		if ((await sortExperts(resourceKind, ids)).data !== true) throw new Error(i18n.global.t('aiExpertUi.cannotSaveOrder'));
		useMessage().success(i18n.global.t('aiExpertUi.orderSaved'));
	} catch (error) {
		experts.value = previous;
		useMessage().error(errorMessage(error, i18n.global.t('aiExpertUi.cannotSaveOrderOriginalOrderRestored')));
	} finally {
		sorting.value = false;
	}
}
function sizeChangeHandle(value: number) {
	size.value = value;
	current.value = 1;
}
function searchExperts() {
	query.value = search.value.trim();
	current.value = 1;
	void load();
}
function resetQuery() {
	search.value = '';
	searchExperts();
}
function refresh() {
	searchExperts();
	void loadSkills();
}
async function load() {
	if (sorting.value) return;
	loadFailed.value = false;
	loading.value = true;
	try {
		const result = await listExperts();
		experts.value = result.data;
	} catch (error: unknown) {
		loadFailed.value = true;
		useMessage().error(errorMessage(error, i18n.global.t('aiExpertUi.cannotLoad')));
	} finally {
		loading.value = false;
	}
}
async function loadSkills() {
	try {
		const result = await listDesktopSkills();
		skills.value = result.data;
	} catch (error: unknown) {
		useMessage().error(errorMessage(error, i18n.global.t('aiExpertUi.cannotLoadLinkedSkillsCheckSkillViewPermissionThen')));
	}
}
async function remove(item: AiExpert) {
	if (!item.expertId) return;
	try {
		await useMessageBox().confirm(i18n.global.t('aiExpertUi.deleteP0TeamsThatReferenceItCannotStartAfter', { p0: item.name }));
	} catch {
		return;
	}
	try {
		const result = await deleteExpert(item.expertId);
		if (result.data !== true) throw new Error(i18n.global.t('aiExpertUi.cannotDeleteRefreshAndTryAgain'));
		await load();
	} catch (error: unknown) {
		useMessage().error(errorMessage(error, i18n.global.t('aiExpertUi.cannotDelete')));
	}
}
function errorMessage(error: unknown, fallback: string) {
	if (error && typeof error === 'object' && 'msg' in error && error.msg) {
		return String(error.msg);
	}
	return error instanceof Error ? error.message : fallback;
}
onMounted(() => {
	void load();
	void loadSkills();
});
</script>

<template>
	<div class="flex min-h-0 min-w-0 flex-1 flex-col">
		<div class="flex min-h-0 min-w-0 flex-1 flex-col">
			<el-row v-show="showSearch" class="shrink-0">
				<el-form inline @submit.prevent="searchExperts">
					<el-form-item :label="$t('aiExpertUi.name')">
						<el-input v-model="search" clearable :placeholder="$t('aiExpertUi.searchNameOrIntroduction')" />
					</el-form-item>
					<el-form-item>
						<el-button icon="Search" type="primary" native-type="submit">{{ $t('aiExpertUi.search') }}</el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ $t('aiExpertUi.reset') }}</el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row class="shrink-0">
				<div class="mb8 w-full">
					<el-button v-auth="'knowledge_aiExpert_add'" icon="FolderAdd" type="primary" class="ml10" @click="formRef?.open(undefined, kind)">
						{{ kind === 'team' ? $t('aiExpertUi.addExpertTeam') : $t('aiExpertUi.addExpert') }}
					</el-button>
					<el-button v-auth="'knowledge_aiExpert_add'" icon="Upload" type="primary" plain @click="importRef?.open()">{{
						$t('aiExpertUi.importArchive')
					}}</el-button>
					<right-toolbar v-model:showSearch="showSearch" class="ml10 mr20 float-right" @queryTable="refresh" />
				</div>
			</el-row>
			<div class="min-h-0 flex-1 overflow-hidden">
				<ExpertList
					:items="pageItems"
					:loading="loading || sorting"
					:sort-disabled="sortDisabled"
					:offset="(current - 1) * size"
					@sort="saveSort"
					@edit="formRef?.open($event)"
					@remove="remove"
				/>
			</div>
			<pagination
				class="shrink-0"
				:current="current"
				:size="size"
				:total="items.length"
				@size-change="sizeChangeHandle"
				@current-change="current = $event"
			/>
		</div>
		<ExpertImport
			ref="importRef"
			@imported="
				emit('kindChange', $event);
				refresh();
			"
		/>
		<ExpertForm ref="formRef" :experts="experts" :skills="skills" @saved="load" />
	</div>
</template>
