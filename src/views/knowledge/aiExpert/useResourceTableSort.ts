import { i18n } from '/@/i18n';
import { nextTick, onBeforeUnmount, watch, type Ref } from 'vue';
import type { TableInstance } from 'element-plus';
import Sortable from 'sortablejs';

/** 只改变当前页占据的位置，其他页的资源保持原顺序。 */
export function reorderResourcePage<T>(items: T[], ids: string[], getId: (item: T) => string | undefined): T[] {
	const positions = new Set(ids);
	const byId = new Map(items.map((item) => [getId(item), item]));
	if (positions.size !== ids.length || ids.some((id) => !byId.has(id)))
		throw new Error(i18n.global.t('aiExpertUi.theResourceListChangedRefreshAndTryAgain'));
	let index = 0;
	return items.map((item) => (positions.has(getId(item) ?? '') ? byId.get(ids[index++])! : item));
}

export function useResourceTableSort(
	table: Ref<TableInstance | undefined>,
	ids: () => string[],
	disabled: () => boolean,
	save: (ids: string[]) => void
) {
	let sortable: Sortable | undefined;
	let draggedIds: string[] = [];
	function destroy() {
		sortable?.destroy();
		sortable = undefined;
	}
	function init() {
		destroy();
		const root: unknown = table.value?.$el;
		if (!(root instanceof HTMLElement) || disabled()) return;
		const body = root.querySelector<HTMLElement>('.el-table__body-wrapper tbody');
		if (!body) return;
		sortable = Sortable.create(body, {
			handle: '.resource-sort-handle',
			draggable: '.el-table__row',
			animation: 300,
			ghostClass: 'resource-sort-ghost',
			onStart() {
				draggedIds = [...ids()];
			},
			onEnd({ oldIndex, newIndex, item, from }) {
				if (oldIndex === undefined || newIndex === undefined || oldIndex === newIndex) return;
				item.remove();
				from.insertBefore(item, from.children[oldIndex] ?? null);
				if (disabled() || draggedIds.join('|') !== ids().join('|')) return;
				const reordered = [...draggedIds];
				const moved = reordered.splice(oldIndex, 1)[0];
				if (!moved) return;
				reordered.splice(newIndex, 0, moved);
				save(reordered);
			},
		});
	}
	watch([table, () => ids().join('|'), disabled], () => void nextTick(init), { immediate: true, flush: 'post' });
	onBeforeUnmount(destroy);
}
