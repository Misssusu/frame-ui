<script setup>
import { computed } from 'vue';
import { ElSelect, ElOption, ElButton } from 'element-plus';

const props = defineProps({
	/** v-model 对象：{ font, size, lineHeight?, bold, italic, underline, align, indent } */
	modelValue: { type: Object, required: true },
	/** 字体/字号/行距备选 */
	fontFamilies: { type: Array, default: () => [] },
	chineseSizes: { type: Array, default: () => [] },
	lineHeights: { type: Array, default: () => [] },
	/** 是否展示行距选择（正文需要，标题可以不需要） */
	showLineHeight: { type: Boolean, default: false },
});

const emit = defineEmits(['update:modelValue']);

const mv = computed({
	get: () => props.modelValue,
	set: (val) => emit('update:modelValue', val),
});

function toggle(key) {
	mv.value = { ...mv.value, [key]: !mv.value[key] };
}
function set(key, val) {
	mv.value = { ...mv.value, [key]: val };
}
</script>

<template>
	<div class="space-y-3">
		<!-- 字体、字号、行距 -->
		<div class="grid grid-cols-12 gap-2">
			<ElSelect class="col-span-4" v-model="mv.font" :placeholder="$t('aiWritterUi.font')" size="default">
				<ElOption v-for="f in fontFamilies" :key="f" :label="f" :value="f" />
			</ElSelect>
			<ElSelect class="col-span-4" v-model="mv.size" :placeholder="$t('aiWritterUi.fontSize')" size="default">
				<ElOption v-for="s in chineseSizes" :key="s" :label="s" :value="s" />
			</ElSelect>
			<ElSelect v-if="showLineHeight" class="col-span-4" v-model="mv.lineHeight" :placeholder="$t('aiWritterUi.lineSpacing')" size="default">
				<ElOption v-for="h in lineHeights" :key="h" :label="h" :value="h" />
			</ElSelect>
		</div>

		<!-- 工具条：B I U -->
		<div class="btn-group w-full justify-start">
			<button type="button" class="btn btn-sm" :class="mv.bold ? 'btn-active' : ''" @click="toggle('bold')" :title="$t('aiWritterUi.bold')">
				<span class="font-bold">B</span>
			</button>
			<button type="button" class="btn btn-sm" :class="mv.italic ? 'btn-active' : ''" @click="toggle('italic')" :title="$t('aiWritterUi.italic')">
				<span class="italic">I</span>
			</button>
			<button
				type="button"
				class="btn btn-sm"
				:class="mv.underline ? 'btn-active' : ''"
				@click="toggle('underline')"
				:title="$t('aiWritterUi.underline')"
			>
				<span class="underline">U</span>
			</button>
		</div>

		<!-- 对齐和缩进 -->
		<div class="grid grid-cols-2 gap-2">
			<ElSelect v-model="mv.align" :placeholder="$t('aiWritterUi.alignment')" size="default">
				<ElOption :label="$t('aiWritterUi.alignLeft')" value="left" />
				<ElOption :label="$t('aiWritterUi.alignCenter')" value="center" />
				<ElOption :label="$t('aiWritterUi.alignRight')" value="right" />
				<ElOption :label="$t('aiWritterUi.justify')" value="justify" />
			</ElSelect>
			<ElSelect v-model="mv.indent" :placeholder="$t('aiWritterUi.indent')" size="default">
				<ElOption label="0" value="0" />
				<ElOption label="2em" value="2em" />
				<ElOption label="4em" value="4em" />
			</ElSelect>
		</div>
	</div>
</template>
