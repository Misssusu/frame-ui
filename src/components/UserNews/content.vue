<template>
	<el-drawer v-model="visible" size="50%" direction="rtl" :title="t('home.announcement')">
		<div class="flex justify-center">
			<div class="w-full max-w-[680px]">
				<h1 class="mb-4 text-2xl font-bold leading-tight text-gray-900 dark:text-gray-50">
					{{ currentNew.title }}
				</h1>

				<div class="flex items-center mb-8 space-x-4 text-sm text-gray-500 dark:text-gray-400">
					<span>{{ currentNew.createBy }}</span>
					<span>·</span>
					<span>{{ currentNew.createTime }}</span>
					<span v-if="currentNew.readFlag === '0'" class="text-orange-400">· {{ $t('msg.unread') }}</span>
				</div>

				<div class="mb-8 border-t border-gray-100 dark:border-gray-800"></div>

				<div class="text-base leading-relaxed text-gray-700 dark:text-gray-300" v-html="currentNew.content"></div>

				<div class="pt-6 mt-12 text-center border-t border-gray-100 dark:border-gray-800">
					<span class="text-xs text-gray-500 dark:text-gray-400">{{ t('home.thanksForReading') }}</span>
				</div>
			</div>
		</div>
	</el-drawer>
</template>

<script setup lang="ts" name="newsLetter">
import { readUserMessage } from '/@/api/admin/message';
import { useMessage } from '/@/hooks/message';
import { useI18n } from 'vue-i18n';
import { flowTaskRequest } from '/@/stores/flowTaskNavigation';

const emit = defineEmits(['refresh', 'navigate']);
const router = useRouter();
const opening = ref(false);
const { t } = useI18n();
const currentNew = ref();
const visible = ref(false);

const openDialog = async (item: any): Promise<void> => {
	if (opening.value) return;
	opening.value = true;
	try {
		if (item.category === '1' && item.businessType === 'FLOW_TASK' && item.businessId) {
			if (!router.getRoutes().some((route) => route.path === '/flow/task/pending')) {
				useMessage().warning('暂无流程待办访问权限');
				return;
			}
			await readMessage(item);
			await router.push({ path: '/flow/task/pending' });
			if (router.currentRoute.value.path !== '/flow/task/pending') return;
			flowTaskRequest.value = { taskId: String(item.businessId) };
			visible.value = false;
			emit('navigate');
			return;
		}
		visible.value = true;
		currentNew.value = item;
		await readMessage(item);
	} catch {
		useMessage().error('消息打开失败，请重试');
	} finally {
		opening.value = false;
	}
};

const readMessage = async (item: any): Promise<void> => {
	if (item.readFlag === '1') {
		return;
	}
	await readUserMessage({ id: item.id });
	item.readFlag = '1';
	emit('refresh');
};

defineExpose({
	openDialog,
});
</script>
