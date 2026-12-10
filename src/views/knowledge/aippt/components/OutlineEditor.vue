<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, reactive, toRef } from 'vue';
import { ArrowDown, ArrowRight, ArrowUp, Delete, Plus, Rank } from '@element-plus/icons-vue';
import { ElMessageBox } from 'element-plus';
import Draggable from 'vuedraggable';
import type { AipptOutline, AipptOutlinePage, AipptOutlineSection } from '/@/types/aippt';
import { validatePlanning } from '../core/planning';

interface Props {
	readonly?: boolean;
}

const props = withDefaults(defineProps<Props>(), { readonly: false });
const readonly = toRef(props, 'readonly');
const model = defineModel<AipptOutline>({ required: true });
const validation = computed(() => validatePlanning(model.value));
const collapsedSections = reactive(new Set<string>());
const collapsedPages = reactive(new Set<string>());

function toggleSection(id: string): void {
	if (collapsedSections.has(id)) collapsedSections.delete(id);
	else collapsedSections.add(id);
}

function togglePage(id: string): void {
	if (collapsedPages.has(id)) collapsedPages.delete(id);
	else collapsedPages.add(id);
}

function expandAll(): void {
	collapsedSections.clear();
	collapsedPages.clear();
}

function collapseAll(): void {
	collapsedSections.clear();
	collapsedPages.clear();
	for (const section of model.value.sections) {
		collapsedSections.add(section.id);
		for (const page of section.pages) collapsedPages.add(page.id);
	}
}

function addSection(): void {
	model.value.sections.push(newSection());
}

async function removeSection(index: number): Promise<void> {
	if (model.value.sections.length <= 1) return;
	try {
		await ElMessageBox.confirm(t('aippt.deletingThisChapterAlsoDeletesAllItsContentSlides'), t('aippt.deleteChapter'), { type: 'warning' });
		model.value.sections.splice(index, 1);
	} catch {
		return;
	}
}

function addPage(section: AipptOutlineSection): void {
	section.pages.push(newPage());
}

function removePage(section: AipptOutlineSection, index: number): void {
	if (section.pages.length <= 1) return;
	section.pages.splice(index, 1);
}

function addPoint(page: AipptOutlinePage): void {
	page.points.push(t('aippt.newKeyPoint'));
}

function removePoint(page: AipptOutlinePage, index: number): void {
	if (page.points.length <= 1) return;
	page.points.splice(index, 1);
}

function movePoint(items: string[], index: number, offset: -1 | 1): void {
	const target = index + offset;
	if (target < 0 || target >= items.length) return;
	const [item] = items.splice(index, 1);
	items.splice(target, 0, item);
}

function trimAll(): void {
	model.value.title = model.value.title.trim();
	model.value.coverSubtitle = model.value.coverSubtitle?.trim() ?? '';
	model.value.endText = model.value.endText.trim();
	for (const section of model.value.sections) {
		section.title = section.title.trim();
		section.description = section.description?.trim() ?? '';
		for (const page of section.pages) {
			page.title = page.title.trim();
			page.points = page.points.map((point) => point.trim());
		}
	}
}

function newSection(): AipptOutlineSection {
	return { id: createId('section'), title: '新章节', description: '', pages: [newPage()] };
}

function newPage(): AipptOutlinePage {
	return { id: createId('page'), title: '新内容页', points: ['新要点'] };
}

function createId(prefix: string): string {
	return `${prefix}-${crypto.randomUUID()}`;
}
</script>

<template>
	<section class="flex min-h-0 flex-col border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)]">
		<div class="flex shrink-0 items-center justify-between gap-4 border-b border-[var(--el-border-color-lighter)] px-4 py-3">
			<h2 class="m-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('aippt.demoOutline') }}</h2>
			<div class="flex shrink-0 items-center gap-1">
				<el-button text @click="expandAll">{{ t('aippt.expandAll') }}</el-button>
				<el-button text @click="collapseAll">{{ t('aippt.collapseAll') }}</el-button>
				<el-tag :type="validation.valid ? 'success' : 'warning'">{{ validation.valid ? t('aippt.validOutline') : t('aippt.needsChanges') }}</el-tag>
			</div>
		</div>

		<el-form class="min-h-0 flex-1 overflow-y-auto" label-position="top" :disabled="readonly" @submit.prevent>
			<Draggable
				v-model="model.sections"
				item-key="id"
				handle=".section-drag-handle"
				animation="180"
				class="divide-y divide-[var(--el-border-color-lighter)]"
				:disabled="readonly"
			>
				<template #item="{ element: section, index: sectionIndex }">
					<article class="bg-[var(--el-bg-color)]">
						<header class="flex min-h-12 items-center justify-between gap-3 bg-[var(--el-fill-color-extra-light)] px-3 py-2">
							<div class="flex items-center gap-2 font-semibold text-[var(--el-text-color-primary)]">
								<el-button
									:icon="collapsedSections.has(section.id) ? ArrowRight : ArrowDown"
									text
									:aria-label="collapsedSections.has(section.id) ? t('aippt.expandChapter') : t('aippt.collapseChapter')"
									@click="toggleSection(section.id)"
								/>
								<el-button v-if="!readonly" class="section-drag-handle !cursor-grab" :icon="Rank" text :aria-label="t('aippt.dragChapter')" />
								<span>{{ t('aippt.chapterNumber', { number: sectionIndex + 1 }) }}</span>
								<span class="font-normal text-[var(--el-text-color-secondary)]">{{ section.title || t('aippt.untitledChapter') }}</span>
							</div>
							<el-button
								v-if="!readonly"
								:icon="Delete"
								text
								type="danger"
								:disabled="model.sections.length === 1"
								:aria-label="t('aippt.deleteChapter')"
								@click="removeSection(sectionIndex)"
							/>
						</header>
						<div
							v-show="!collapsedSections.has(section.id)"
							class="grid gap-3 border-t border-[var(--el-border-color-lighter)] px-4 py-3 md:grid-cols-2"
						>
							<el-input v-model="section.title" maxlength="255" :placeholder="t('aippt.chapterTitle')" @blur="trimAll" />
							<el-input v-model="section.description" maxlength="1000" :placeholder="t('aippt.chapterSummaryOptional')" @blur="trimAll" />
						</div>

						<Draggable
							v-show="!collapsedSections.has(section.id)"
							v-model="section.pages"
							item-key="id"
							handle=".page-drag-handle"
							animation="180"
							:group="{ name: 'aippt-content-pages', pull: section.pages.length > 1, put: true }"
							class="divide-y divide-[var(--el-border-color-lighter)] border-t border-[var(--el-border-color-lighter)]"
							:disabled="readonly"
						>
							<template #item="{ element: page, index: pageIndex }">
								<article class="bg-[var(--el-bg-color)] pl-8 max-sm:pl-3">
									<header class="flex min-h-11 items-center justify-between gap-3 pr-3">
										<div class="flex items-center gap-2 text-sm font-medium text-[var(--el-text-color-primary)]">
											<el-button
												:icon="collapsedPages.has(page.id) ? ArrowRight : ArrowDown"
												text
												:aria-label="collapsedPages.has(page.id) ? t('aippt.expandContentSlide') : t('aippt.collapseContentSlide')"
												@click="togglePage(page.id)"
											/>
											<el-button v-if="!readonly" class="page-drag-handle !cursor-grab" :icon="Rank" text :aria-label="t('aippt.dragContentSlide')" />
											<span>{{ sectionIndex + 1 }}.{{ pageIndex + 1 }}</span>
											<span class="font-normal text-[var(--el-text-color-secondary)]">{{ page.title || t('aippt.untitledContentSlide') }}</span>
										</div>
										<el-button
											v-if="!readonly"
											:icon="Delete"
											text
											type="danger"
											:disabled="section.pages.length === 1"
											:aria-label="t('aippt.deleteContentSlide')"
											@click="removePage(section, pageIndex)"
										/>
									</header>
									<div
										v-show="!collapsedPages.has(page.id)"
										class="grid gap-3 border-t border-[var(--el-border-color-lighter)] py-3 pr-4 md:grid-cols-[minmax(180px,0.8fr)_minmax(280px,1.2fr)]"
									>
										<el-input v-model="page.title" class="self-start" maxlength="255" :placeholder="t('aippt.contentSlideTitle')" @blur="trimAll" />
										<div class="grid gap-2">
											<div v-for="(point, pointIndex) in page.points" :key="`${page.id}-${pointIndex}`" class="flex items-start gap-2">
												<el-input v-model="page.points[pointIndex]" maxlength="1000" :placeholder="t('aippt.slideKeyPoints')" @blur="trimAll" />
												<div v-if="!readonly" class="flex shrink-0">
													<el-button
														:icon="ArrowUp"
														text
														:disabled="pointIndex === 0"
														:aria-label="t('aippt.moveKeyPointUp')"
														@click="movePoint(page.points, pointIndex, -1)"
													/>
													<el-button
														:icon="ArrowDown"
														text
														:disabled="pointIndex === page.points.length - 1"
														:aria-label="t('aippt.moveKeyPointDown')"
														@click="movePoint(page.points, pointIndex, 1)"
													/>
													<el-button
														:icon="Delete"
														text
														type="danger"
														:disabled="page.points.length === 1"
														:aria-label="t('aippt.deleteKeyPoint')"
														@click="removePoint(page, pointIndex)"
													/>
												</div>
											</div>
											<el-button v-if="!readonly" :icon="Plus" text type="primary" @click="addPoint(page)">{{ t('aippt.addKeyPoint') }}</el-button>
										</div>
									</div>
								</article>
							</template>
						</Draggable>
						<div v-show="!collapsedSections.has(section.id)" class="border-t border-[var(--el-border-color-lighter)] px-4 py-2 pl-12">
							<el-button v-if="!readonly" :icon="Plus" text type="primary" @click="addPage(section)">{{ t('aippt.addContentSlide') }}</el-button>
						</div>
					</article>
				</template>
			</Draggable>
			<div class="border-t border-[var(--el-border-color-lighter)] p-3">
				<el-button v-if="!readonly" :icon="Plus" text type="primary" @click="addSection">{{ t('aippt.addChapter') }}</el-button>
			</div>
		</el-form>

		<el-alert v-if="validation.errors.length" class="shrink-0" type="warning" :closable="false" show-icon :title="validation.errors[0]">
			<template v-if="validation.errors.length > 1" #default>{{ t('aippt.remainingIssues', { count: validation.errors.length - 1 }) }}</template>
		</el-alert>
	</section>
</template>
