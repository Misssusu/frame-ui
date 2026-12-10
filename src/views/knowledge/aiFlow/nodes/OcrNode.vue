<template>
	<div>
		<div class="py-2 px-3">
			<div class="input-params">
				<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
					<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-var" />
					<span class="px-1 mr-1 text-[10px] font-bold bg-white rounded">imageUrl</span>
				</div>
			</div>
			<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-ocr" />
				<span class="text-gray-500 font-medium">{{
					node.ocrParams?.ocrTitle || node.ocrParams?.ocrId || $t('aiFlowMessages.noTemplateSelected')
				}}</span>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'OcrNode' });
defineProps<{ node: NodeOfType<'ocr'> }>();
</script>
