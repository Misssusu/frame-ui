<template>
	<el-drawer :title="$t('aiChatUi.selectFunction')" v-model="functionVisible" close-on-click-modal>
		<ul role="list" class="grid grid-cols-1 gap-6">
			<li
				class="rounded-lg shadow bg-slate-50 dark:bg-slate-900 cursor-pointer"
				v-for="func in functionList"
				:key="func.funcName"
				:class="{ 'ring-2 ring-primary': selectedId === String(func.funcName) }"
				:aria-current="selectedId === String(func.funcName) ? 'true' : undefined"
				@click="selectFunction(func)"
			>
				<div class="flex items-center justify-between w-full p-6 space-x-6 group">
					<div class="flex-1 truncate">
						<h3
							class="text-sm font-medium truncate transition-colors text-slate-900 group-hover:text-blue-600 dark:text-slate-200 dark:group-hover:text-blue-600"
						>
							{{ func.funcName }}
						</h3>
						<p class="mt-1 text-sm truncate text-slate-500">{{ func.showInfo }}</p>
					</div>
					<svg
						xmlns="http://www.w3.org/2000/svg"
						class="flex-shrink-0 w-6 h-6 text-slate-900 dark:text-slate-200 group-hover:text-blue-600"
						viewBox="0 0 24 24"
						stroke-width="2"
						stroke="currentColor"
						fill="none"
						stroke-linecap="round"
						stroke-linejoin="round"
					>
						<path stroke="none" d="M0 0h24v24H0z" fill="none" />
						<path d="M9 4h6a2 2 0 0 1 2 2v14l-5 -3l-5 3v-14a2 2 0 0 1 2 -2" />
					</svg>
				</div>
			</li>
		</ul>
	</el-drawer>
</template>
<script setup lang="ts" name="AifunctionsDialog">
import { fetchList } from '/@/api/knowledge/aiFunc';

defineProps<{ selectedId?: string }>();

const emit = defineEmits(['refresh']);
const functionVisible = ref(false);
const functionList = ref([]);

const selectFunction = (func: any) => {
	functionVisible.value = false;
	emit('refresh', func);
};

const queryFunctionList = async () => {
	const { data } = await fetchList({ systemFlag: '0' });
	functionList.value = data;
};

const openDialog = () => {
	functionVisible.value = true;
	queryFunctionList();
};

defineExpose({ openDialog });
</script>
