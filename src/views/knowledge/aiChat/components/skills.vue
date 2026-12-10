<template>
	<el-drawer :title="$t('aiChatUi.selectSkills')" v-model="skillsVisible" close-on-click-modal>
		<ul role="list" class="grid grid-cols-1 gap-4">
			<li v-for="skill in skillList" :key="skill.skillId">
				<button
					type="button"
					:aria-pressed="isSelected(skill.skillId)"
					class="w-full text-start transition-all border rounded-lg shadow cursor-pointer"
					:class="
						isSelected(skill.skillId)
							? 'border-emerald-500 bg-emerald-50 dark:bg-emerald-950/30 dark:border-emerald-400'
							: 'border-transparent bg-slate-50 dark:bg-slate-900 hover:border-blue-300 dark:hover:border-blue-500'
					"
					@click="toggleSkill(skill)"
				>
					<div class="flex items-center justify-between w-full p-6 space-x-6 group">
						<div class="flex-1 truncate">
							<h3
								class="text-sm font-medium truncate transition-colors"
								:class="
									isSelected(skill.skillId)
										? 'text-emerald-700 dark:text-emerald-300'
										: 'text-slate-900 group-hover:text-blue-600 dark:text-slate-200 dark:group-hover:text-blue-600'
								"
							>
								{{ skill.name }}
							</h3>
							<p class="mt-1 text-sm truncate text-slate-500">
								{{ skill.description || $t('aiChatUi.noDescription') }}
							</p>
						</div>
						<div
							class="flex items-center justify-center w-6 h-6 text-xs font-semibold transition-colors border rounded-full"
							:class="
								isSelected(skill.skillId)
									? 'border-emerald-500 bg-emerald-500 text-white'
									: 'border-slate-300 text-slate-400 dark:border-slate-600 dark:text-slate-500'
							"
						>
							{{ isSelected(skill.skillId) ? '✓' : '' }}
						</div>
					</div>
				</button>
			</li>
		</ul>

		<template #footer>
			<div class="flex items-center justify-end gap-3">
				<el-button @click="clearSelection">{{ $t('aiChatUi.clearSelection') }}</el-button>
				<el-button type="primary" @click="confirmSelection">{{ $t('aiChatUi.confirmSelection') }}</el-button>
			</div>
		</template>
	</el-drawer>
</template>

<script setup lang="ts" name="AiSkillsDialog">
import { useAsyncState } from '@vueuse/core';
import { list } from '/@/api/knowledge/aiSkills';

interface SkillItem {
	skillId: string | number;
	name: string;
	description?: string;
	skillEnabled?: string;
}

interface SkillSelectionPayload {
	skillId: string;
	skillNames: string[];
}

const emit = defineEmits<{
	(event: 'refresh', payload: SkillSelectionPayload): void;
}>();

const props = defineProps<{ selectedId?: string }>();
watch(
	() => props.selectedId,
	(value) => {
		selectedSkillId.value = value?.split(',').filter(Boolean)[0] ?? '';
	}
);

const skillsVisible = ref(false);
const selectedSkillId = ref<string>('');

const { state: skillList, execute: fetchSkillList } = useAsyncState(
	async () => {
		const { data } = await list();
		return (data || []).filter((item: SkillItem) => item.skillEnabled === '1');
	},
	[],
	{ immediate: false, onError: () => [] }
);

const selectedSkillName = computed(() => {
	const found = skillList.value.find((item: SkillItem) => String(item.skillId) === selectedSkillId.value);
	return found?.name ?? '';
});

const isSelected = (skillId: string | number) => selectedSkillId.value === String(skillId);

const toggleSkill = (skill: SkillItem) => {
	const targetId = String(skill.skillId);
	selectedSkillId.value = isSelected(targetId) ? '' : targetId;
};

const confirmSelection = () => {
	skillsVisible.value = false;
	emit('refresh', {
		skillId: selectedSkillId.value,
		skillNames: selectedSkillName.value ? [selectedSkillName.value] : [],
	});
};

const clearSelection = () => {
	selectedSkillId.value = '';
	skillsVisible.value = false;
	emit('refresh', {
		skillId: '',
		skillNames: [],
	});
};

const openDialog = (skillIds: string[] = []) => {
	selectedSkillId.value = skillIds.filter(Boolean)[0] ?? '';
	skillsVisible.value = true;
	fetchSkillList();
};

defineExpose({ openDialog });
</script>
