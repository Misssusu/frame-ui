<script setup lang="ts" name="PosterThumbnail">
import { useResizeObserver } from '@vueuse/core';
import { POSTER_BASE_WIDTH } from '../types';

interface Props {
	templateCode?: string;
	title: string;
}

const props = defineProps<Props>();

const frameRef = useTemplateRef<HTMLElement>('frameRef');
const shadowHostRef = useTemplateRef<HTMLElement>('shadowHostRef');
const posterContentRef = shallowRef<HTMLElement>();
const framePadding = 8;

let shadowRoot: ShadowRoot | undefined;

function fitPoster() {
	const frame = frameRef.value;
	const content = posterContentRef.value;
	if (!frame || !content) return;

	content.style.setProperty('width', `${POSTER_BASE_WIDTH}px`, 'important');
	content.style.setProperty('max-width', 'none', 'important');
	content.style.setProperty('margin', '0', 'important');
	content.style.setProperty('transform', 'none', 'important');

	const naturalHeight = Math.max(content.scrollHeight, content.offsetHeight, 1);
	const availableWidth = Math.max(frame.clientWidth - framePadding * 2, 1);
	const availableHeight = Math.max(frame.clientHeight - framePadding * 2, 1);
	const scale = Math.min(availableWidth / POSTER_BASE_WIDTH, availableHeight / naturalHeight, 1);
	const offsetX = (frame.clientWidth - POSTER_BASE_WIDTH * scale) / 2;
	const offsetY = (frame.clientHeight - naturalHeight * scale) / 2;

	content.style.setProperty('transform-origin', 'top left', 'important');
	content.style.setProperty('transform', `translate(${offsetX}px, ${offsetY}px) scale(${scale})`, 'important');
}

function renderTemplate() {
	const host = shadowHostRef.value;
	if (!host) return;

	if (shadowRoot?.host !== host) {
		shadowRoot = host.shadowRoot ?? host.attachShadow({ mode: 'open' });
	}
	shadowRoot.innerHTML = `<div data-poster-thumbnail>${props.templateCode ?? ''}</div>`;
	posterContentRef.value = shadowRoot.querySelector<HTMLElement>('[data-poster-thumbnail]') ?? undefined;
	nextTick(fitPoster);
}

onMounted(renderTemplate);
watch(() => props.templateCode, renderTemplate, { flush: 'post' });

useResizeObserver(frameRef, fitPoster);
useResizeObserver(posterContentRef, fitPoster);
</script>

<template>
	<div ref="frameRef" class="relative h-full w-full overflow-hidden bg-base-200/60">
		<div
			v-if="templateCode"
			ref="shadowHostRef"
			class="pointer-events-none absolute inset-0"
			role="img"
			:aria-label="$t('poster.thumbnailAlt', { name: title })"
		></div>
		<div v-else class="flex h-full items-center justify-center text-xs text-base-content/35">{{ $t('poster.noPreview') }}</div>
	</div>
</template>
