import { computed, type Ref } from 'vue';
import { isStreamingRef, parseTemplateRefs, resolveEndTemplateRef, type TemplateRef } from '/@/views/knowledge/aiFlow/utils/validate';

export function useEndTemplate(node: Ref<any>, allNodes: Ref<any[]>) {
	const refs = computed<TemplateRef[]>(() => parseTemplateRefs(node.value?.endParams?.template || ''));
	const refsWithMode = computed(() =>
		refs.value.map((ref) => {
			const resolved = resolveEndTemplateRef(node.value, ref);
			return { ...resolved, streaming: isStreamingRef(ref, node.value, allNodes.value) };
		})
	);
	return { refs, refsWithMode };
}
