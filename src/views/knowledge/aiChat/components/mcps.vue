<template>
	<el-drawer :title="$t('aiChatUi.selectMCP')" v-model="mcpVisible" close-on-click-modal>
		<ul role="list" class="grid grid-cols-1 gap-6">
			<li
				class="rounded-lg shadow bg-slate-50 dark:bg-slate-900 cursor-pointer"
				v-for="mcp in mcpList"
				:key="mcp.mcpId"
				:class="{ 'ring-2 ring-primary': selectedId === String(mcp.mcpId) }"
				:aria-current="selectedId === String(mcp.mcpId) ? 'true' : undefined"
				@click="selectMcp(mcp)"
			>
				<div class="flex justify-between items-center p-6 space-x-6 w-full group">
					<div class="flex-1 truncate">
						<h3
							class="text-sm font-medium truncate transition-colors text-slate-900 group-hover:text-blue-600 dark:text-slate-200 dark:group-hover:text-blue-600"
						>
							{{ mcp.name }}
						</h3>
						<p class="mt-1 text-sm truncate text-slate-500">{{ mcp.description || $t('aiChatUi.noDescription') }}</p>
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
<script setup lang="ts" name="AiMcpsDialog">
import { list } from '/@/api/knowledge/aiMcpConfig';

defineProps<{ selectedId?: string }>();

const emit = defineEmits(['refresh']);
const mcpVisible = ref(false);
const mcpList = ref([]);

const selectMcp = (mcp: any) => {
	mcpVisible.value = false;
	emit('refresh', { mcpId: mcp.mcpId, mcpName: mcp.name });
};

const queryMcpList = async () => {
	try {
		const { data } = await list();
		mcpList.value = data;
	} catch (error) {
		console.error('Failed to fetch MCP list:', error);
	}
};

const openDialog = () => {
	mcpVisible.value = true;
	queryMcpList();
};

defineExpose({ openDialog });
</script>
