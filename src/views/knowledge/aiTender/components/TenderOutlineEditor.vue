<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, ref, shallowRef } from 'vue';
import { watchImmediate } from '@vueuse/core';
import { Delete, MagicStick, Plus, Rank } from '@element-plus/icons-vue';
import type { AllowDragFunction, AllowDropFunction } from 'element-plus';
import type { AiTenderId, AiTenderItem, AiTenderSection, AiTenderSectionDraft } from '/@/types/aiTender';

interface Props {
	sections: AiTenderSection[];
	items: AiTenderItem[];
	saving?: boolean;
	busy?: boolean;
	disabled?: boolean;
}

interface Emits {
	save: [sections: AiTenderSectionDraft[]];
	generate: [];
	'dirty-change': [dirty: boolean];
}

interface EditableSection extends Omit<AiTenderSectionDraft, 'sectionNo' | 'children'> {
	_clientKey: string;
	sectionNo: string;
	children: EditableSection[];
}

const props = withDefaults(defineProps<Props>(), {
	saving: false,
	busy: false,
	disabled: false,
});
const emit = defineEmits<Emits>();

const MAX_DEPTH = 8;
const MAX_SIBLINGS = 200;
const MAX_SECTIONS = 1_000;
const treeProps = {
	children: 'children',
	label: 'title',
};
const draftSections = ref<EditableSection[]>([]);
const sourceSignature = shallowRef('[]');
const treeRenderKey = shallowRef(0);
let localKeySequence = 0;

const controlsDisabled = computed(() => props.disabled || props.saving || props.busy);
const sectionCount = computed(() => countSections(draftSections.value));
const maxDepth = computed(() => getMaxDepth(draftSections.value));
const hasIncompleteSection = computed(() => hasBlankTitle(draftSections.value));
const responseItems = computed(() => props.items.filter((item) => item.itemType !== 'RISK'));
const hasInvalidLeaf = computed(() => validateLeaves(draftSections.value));
const hasLimitViolation = computed(() => sectionCount.value > MAX_SECTIONS || maxDepth.value > MAX_DEPTH || hasTooManySiblings(draftSections.value));
const isDirty = computed(() => JSON.stringify(serializeSections(draftSections.value)) !== sourceSignature.value);

watchImmediate(
	() => props.sections,
	(sections) => {
		const editableSections = buildEditableTree(sections);
		draftSections.value = editableSections;
		sourceSignature.value = JSON.stringify(serializeSections(editableSections));
	},
	{ deep: true }
);
watchImmediate(isDirty, (dirty) => emit('dirty-change', dirty));

function createLocalKey(): string {
	localKeySequence += 1;
	return `new-section-${Date.now()}-${localKeySequence}`;
}

function buildEditableTree(sections: readonly AiTenderSection[]): EditableSection[] {
	const nodes = new Map<AiTenderId, EditableSection>();
	const orderedNodes: EditableSection[] = [];

	function collect(items: readonly AiTenderSection[], fallbackParentId: AiTenderId | null, fallbackLevel: number): void {
		for (const section of items) {
			const id = String(section.id);
			if (nodes.has(id)) continue;
			const parentId = section.parentId == null ? fallbackParentId : String(section.parentId);
			const node: EditableSection = {
				_clientKey: `section-${id}`,
				id,
				parentId,
				sourceItemId: section.sourceItemId == null ? null : String(section.sourceItemId),
				sectionNo: section.sectionNo ?? '',
				title: section.title ?? '',
				level: Number(section.level ?? fallbackLevel),
				sortOrder: Number(section.sortOrder ?? orderedNodes.length),
				planJson: section.planJson ?? null,
				contentMd: section.contentMd ?? null,
				children: [],
			};
			nodes.set(id, node);
			orderedNodes.push(node);
			collect(section.children ?? [], id, node.level + 1);
		}
	}

	collect(sections, null, 1);
	const roots: EditableSection[] = [];
	for (const node of orderedNodes) {
		const parent = node.parentId ? nodes.get(node.parentId) : undefined;
		if (parent && parent !== node) parent.children.push(node);
		else roots.push(node);
	}
	sortTree(roots);
	return roots;
}

function sortTree(sections: EditableSection[]): void {
	sections.sort((left, right) => left.sortOrder - right.sortOrder);
	for (const section of sections) sortTree(section.children);
}

function countSections(sections: readonly EditableSection[]): number {
	return sections.reduce((total, section) => total + 1 + countSections(section.children), 0);
}

function getMaxDepth(sections: readonly EditableSection[], depth = 1): number {
	if (!sections.length) return 0;
	return Math.max(...sections.map((section) => Math.max(depth, getMaxDepth(section.children, depth + 1))));
}

function hasBlankTitle(sections: readonly EditableSection[]): boolean {
	return sections.some((section) => !section.title.trim() || hasBlankTitle(section.children));
}

function hasTooManySiblings(sections: readonly EditableSection[]): boolean {
	return sections.length > MAX_SIBLINGS || sections.some((section) => hasTooManySiblings(section.children));
}

function validateLeaves(sections: readonly EditableSection[], depth = 1): boolean {
	return sections.some((section) => {
		if (section.children.length) return validateLeaves(section.children, depth + 1);
		return depth < 3 || !section.sourceItemId;
	});
}

function createSection(parent: EditableSection | null): EditableSection {
	const siblings = parent?.children ?? draftSections.value;
	const title = parent ? `${parent.title || '当前章节'}响应内容` : '';
	return {
		_clientKey: createLocalKey(),
		parentId: parent?.id ?? null,
		sourceItemId: parent?.sourceItemId ?? responseItems.value[0]?.id ?? null,
		sectionNo: '',
		title,
		level: parent ? parent.level + 1 : 1,
		sortOrder: siblings.length,
		planJson: JSON.stringify({ objective: title || t('aiTender.prepareACompleteVerifiableBidResponse'), keyPoints: [] }),
		contentMd: null,
		children: [],
	};
}

function addRootSection(): void {
	if (controlsDisabled.value || draftSections.value.length >= MAX_SIBLINGS || sectionCount.value >= MAX_SECTIONS) return;
	draftSections.value.push(createSection(null));
}

function addChildSection(parent: EditableSection): void {
	if (controlsDisabled.value || parent.level >= MAX_DEPTH || parent.children.length >= MAX_SIBLINGS || sectionCount.value >= MAX_SECTIONS) return;
	parent.children.push(createSection(parent));
}

function removeSection(clientKey: string, sections = draftSections.value): boolean {
	const index = sections.findIndex((section) => section._clientKey === clientKey);
	if (index >= 0) {
		sections.splice(index, 1);
		return true;
	}
	return sections.some((section) => removeSection(clientKey, section.children));
}

function renumberSections(sections: EditableSection[], parentNo = '', level = 1, parentId: AiTenderId | null = null): void {
	sections.forEach((section, index) => {
		section.parentId = parentId;
		section.sectionNo = parentNo ? `${parentNo}.${index + 1}` : String(index + 1);
		section.level = level;
		section.sortOrder = index;
		renumberSections(section.children, section.sectionNo, level + 1, section.id ?? null);
	});
}

function moveSection(clientKey: string, offset: -1 | 1, sections = draftSections.value): boolean {
	const index = sections.findIndex((section) => section._clientKey === clientKey);
	if (index >= 0) {
		const targetIndex = index + offset;
		if (targetIndex < 0 || targetIndex >= sections.length) return false;
		const [section] = sections.splice(index, 1);
		sections.splice(targetIndex, 0, section);
		renumberSections(draftSections.value);
		treeRenderKey.value += 1;
		return true;
	}
	return sections.some((section) => moveSection(clientKey, offset, section.children));
}

const allowOutlineDrag: AllowDragFunction = () => !controlsDisabled.value;
const allowOutlineDrop: AllowDropFunction = (draggingNode, dropNode, type) => type !== 'inner' && draggingNode.parent === dropNode.parent;

function handleOutlineDrop(): void {
	renumberSections(draftSections.value);
	treeRenderKey.value += 1;
}

function serializeSections(sections: readonly EditableSection[], level = 1, parentId: AiTenderId | null = null): AiTenderSectionDraft[] {
	return sections.map((section, index) => {
		const children = serializeSections(section.children, level + 1, section.id ?? null);
		return {
			id: section.id,
			parentId,
			sourceItemId: section.sourceItemId ?? null,
			sectionNo: section.sectionNo.trim() || null,
			title: section.title.trim(),
			level,
			sortOrder: index,
			planJson:
				children.length > 0
					? section.planJson ?? null
					: section.planJson?.trim() || JSON.stringify({ objective: `完整响应“${section.title.trim()}”`, keyPoints: [] }),
			contentMd: section.contentMd ?? null,
			children,
		};
	});
}

function save(): void {
	if (controlsDisabled.value || !isDirty.value || hasIncompleteSection.value || hasInvalidLeaf.value || hasLimitViolation.value) return;
	emit('save', serializeSections(draftSections.value));
}
</script>

<template>
	<section class="min-h-full bg-[var(--el-bg-color)]">
		<header class="flex min-h-10 items-center justify-between gap-3 border-b border-[var(--el-border-color-lighter)] pb-2 max-[860px]:flex-wrap">
			<div class="flex min-w-0 flex-wrap items-center gap-2">
				<span
					class="rounded-full border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-2.5 py-1 text-[11px] text-[var(--el-text-color-secondary)]"
					>{{ t('aiTender.chapterCount', { count: sectionCount }) }}</span
				>
				<span
					class="rounded-full border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-2.5 py-1 text-[11px] text-[var(--el-text-color-secondary)]"
					>{{ t('aiTender.levelCount', { count: maxDepth }) }}</span
				>
				<span
					class="rounded-full border border-[color-mix(in_srgb,var(--el-color-primary)_25%,var(--el-border-color-lighter))] bg-[var(--el-fill-color-extra-light)] px-2.5 py-1 text-[11px] text-[var(--el-color-primary)]"
					>{{ t('aiTender.saveTree') }}</span
				>
			</div>
			<div class="flex shrink-0 gap-2 max-[860px]:w-full max-[860px]:flex-wrap">
				<el-button size="small" type="primary" plain :icon="MagicStick" :loading="busy" :disabled="disabled || saving" @click="emit('generate')">
					{{ draftSections.length ? t('aiTender.regenerateOutline') : t('aiTender.generateOutlineWithAi') }}
				</el-button>
				<el-button
					type="primary"
					size="small"
					:loading="saving"
					:disabled="disabled || busy || !isDirty || hasIncompleteSection || hasInvalidLeaf || hasLimitViolation || sectionCount === 0"
					@click="save"
					>{{ t('aiTender.saveOutline') }}</el-button
				>
			</div>
		</header>

		<div
			class="mt-3 flex items-center justify-between gap-4 rounded-t-[10px] border border-b-0 border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-3.5 py-2.5"
		>
			<div>
				<strong class="text-sm text-[var(--el-text-color-primary)]">{{ t('aiTender.chapterTree') }}</strong>
				<small class="ml-2.5 text-[11px] text-[var(--el-text-color-secondary)]">{{ t('aiTender.dragNumbersToReorderSiblingsYouCanAlsoAdd') }}</small>
			</div>
			<el-button
				:icon="Plus"
				type="primary"
				text
				:disabled="controlsDisabled || draftSections.length >= MAX_SIBLINGS || sectionCount >= MAX_SECTIONS"
				@click="addRootSection"
				>{{ t('aiTender.addTopLevelChapter') }}</el-button
			>
		</div>

		<el-tree
			v-if="draftSections.length"
			:key="treeRenderKey"
			class="outline-tree overflow-hidden rounded-b-[10px] border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] py-2"
			:data="draftSections"
			:props="treeProps"
			node-key="_clientKey"
			default-expand-all
			draggable
			:allow-drag="allowOutlineDrag"
			:allow-drop="allowOutlineDrop"
			:expand-on-click-node="false"
			:render-after-expand="false"
			:indent="24"
			@node-drop="handleOutlineDrop"
		>
			<template #default="{ data }">
				<div class="flex w-full min-w-0 items-center gap-2 py-[7px] pr-3 max-[860px]:flex-wrap">
					<span
						class="grid h-6 min-w-[30px] place-items-center rounded-md bg-[color-mix(in_srgb,var(--el-color-primary)_9%,var(--el-fill-color-light))] font-mono text-[10px] font-bold text-[var(--el-color-primary)]"
					>
						L{{ data.level }}
					</span>
					<span
						class="flex w-20 shrink-0 cursor-grab select-none items-center justify-center gap-1.5 truncate rounded-md border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] px-2 py-[5px] text-center font-mono text-[11px] text-[var(--el-text-color-secondary)] hover:border-[color-mix(in_srgb,var(--el-color-primary)_35%,var(--el-border-color-lighter))] hover:text-[var(--el-color-primary)] active:cursor-grabbing"
						:class="{ 'cursor-not-allowed opacity-60': controlsDisabled }"
						:title="controlsDisabled ? t('aiTender.sortingIsUnavailableInTheCurrentState') : t('aiTender.dragNumbersToReorderSiblingChapters')"
						:tabindex="controlsDisabled ? -1 : 0"
						role="button"
						:aria-label="t('aiTender.dragToReorderOrUseTheUpAndDown', { value0: data.sectionNo || t('aiTender.currentChapter') })"
						@keydown.up.prevent.stop="moveSection(data._clientKey, -1)"
						@keydown.down.prevent.stop="moveSection(data._clientKey, 1)"
					>
						<el-icon aria-hidden="true"><Rank /></el-icon>
						<span class="truncate">{{ data.sectionNo || t('aiTender.automaticNumbering') }}</span>
					</span>
					<el-input
						v-model="data.title"
						class="min-w-[180px] max-[860px]:order-2 max-[860px]:ml-[38px] max-[860px]:w-[calc(100%-40px)] max-[860px]:basis-[calc(100%-40px)]"
						:class="data.children.length === 0 ? 'flex-[0_1_38%] max-[1180px]:flex-[0_1_42%]' : 'flex-1'"
						size="small"
						maxlength="200"
						:placeholder="t('aiTender.enterAChapterTitle')"
						:disabled="controlsDisabled"
						@click.stop
					/>
					<el-select
						v-if="data.children.length === 0"
						v-model="data.sourceItemId"
						class="min-w-[380px] flex-1 max-[1180px]:min-w-[280px] max-[860px]:min-w-[220px]"
						size="small"
						filterable
						:placeholder="t('aiTender.linkedResponseItems')"
						:disabled="controlsDisabled"
						@click.stop
					>
						<el-option
							v-for="item in responseItems"
							:key="item.id"
							:label="`${
								item.itemType === 'SCORE'
									? t('aiTender.scoring')
									: item.itemType === 'DISQUALIFICATION'
									? t('aiTender.disqualification')
									: t('aiTender.requirements')
							} · ${item.title}`"
							:value="item.id"
						/>
					</el-select>
					<div class="flex shrink-0 items-center" @click.stop>
						<el-button
							:icon="Plus"
							type="primary"
							text
							:disabled="controlsDisabled || data.level >= MAX_DEPTH || data.children.length >= MAX_SIBLINGS || sectionCount >= MAX_SECTIONS"
							:title="data.level >= MAX_DEPTH ? t('aiTender.theOutlineSupportsAtMostLevels', { value0: MAX_DEPTH }) : t('aiTender.addChildChapter')"
							:aria-label="t('aiTender.addChildChapter')"
							@click="addChildSection(data)"
						/>
						<el-popconfirm :title="t('aiTender.thisAlsoDeletesAllChildChaptersContinue')" width="230" @confirm="removeSection(data._clientKey)">
							<template #reference>
								<el-button :icon="Delete" type="danger" text :disabled="controlsDisabled" :aria-label="t('aiTender.deleteChapter')" />
							</template>
						</el-popconfirm>
					</div>
				</div>
			</template>
		</el-tree>

		<el-empty v-else :image-size="80" :description="t('aiTender.noOutlineGenerated')">
			<el-button :icon="Plus" type="primary" :disabled="controlsDisabled || sectionCount >= MAX_SECTIONS" @click="addRootSection">{{
				t('aiTender.createATopLevelChapterManually')
			}}</el-button>
		</el-empty>

		<p v-if="hasLimitViolation" class="mb-0 mt-3.5 text-right text-xs text-[var(--el-color-warning)]">
			{{ t('aiTender.outlineLimits', { depth: MAX_DEPTH, siblings: MAX_SIBLINGS, total: MAX_SECTIONS }) }}
		</p>
		<p v-else-if="hasIncompleteSection" class="mb-0 mt-3.5 text-right text-xs text-[var(--el-color-warning)]">
			{{ t('aiTender.completeAllChapterTitlesBeforeSavingNumbersAreOptional') }}
		</p>
		<p v-else-if="hasInvalidLeaf" class="mb-0 mt-3.5 text-right text-xs text-[var(--el-color-warning)]">
			{{ t('aiTender.theOutlineRequiresAtLeastThreeLevelsEachLeaf') }}
		</p>
	</section>
</template>

<style scoped>
/* Element Plus 在 el-tree 内部生成节点内容层，模板无法为该 DOM 直接挂 utility class。 */
.outline-tree :deep(.el-tree-node__content) {
	height: auto;
	min-height: 48px;
	border-bottom: 1px solid var(--el-border-color-extra-light);
}

/* Element Plus 在 el-tree 内部生成末级节点结构，模板无法为其末项内容层直接挂 utility class。 */
.outline-tree :deep(.el-tree-node:last-child > .el-tree-node__content) {
	border-bottom: 0;
}

/* Element Plus 的树节点悬停目标是内部内容层，模板无法为该 DOM 直接挂 utility class。 */
.outline-tree :deep(.el-tree-node__content:hover) {
	background: color-mix(in srgb, var(--el-color-primary) 5%, var(--el-fill-color-light));
}
</style>
