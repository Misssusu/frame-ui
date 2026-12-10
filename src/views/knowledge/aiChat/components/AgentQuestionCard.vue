<template>
	<form ref="card" class="mb-4 rounded-xl border border-primary/30 bg-base-100 p-4 text-base-content" @submit.prevent="submit">
		<button
			v-if="answered"
			type="button"
			class="flex w-full items-center justify-between gap-3 text-sm"
			:aria-expanded="expanded"
			@click="expanded = !expanded"
		>
			<span>{{ $t('aiChatUi.agentQuestion.replied') }}</span>
			<span class="text-xs opacity-70">{{ $t(expanded ? 'aiChatUi.agentQuestion.hideAnswer' : 'aiChatUi.agentQuestion.showAnswer') }}</span>
		</button>
		<div v-show="!answered || expanded" :class="{ 'mt-3': answered }">
			<p v-if="!answered" class="mb-3 text-sm font-semibold">{{ $t('aiChatUi.agentQuestion.title') }}</p>
			<fieldset v-for="(question, index) in request.questions" :key="index" :disabled="disabled" class="mb-4 min-w-0">
				<legend class="mb-2 text-sm font-medium">{{ question.header }} · {{ question.question }}</legend>
				<label
					v-for="option in question.options"
					:key="option.label"
					class="mb-2 flex cursor-pointer items-start gap-2 rounded-lg border border-base-300 p-3"
				>
					<input
						:type="question.multiple ? 'checkbox' : 'radio'"
						:name="`${request.id}-${index}`"
						:checked="selected[index]?.includes(option.label)"
						class="mt-1 accent-primary"
						@change="select(index, option.label, question.multiple)"
					/>
					<span class="min-w-0 text-sm"
						><span class="block">{{ option.label }}</span
						><span class="block text-xs opacity-70">{{ option.description }}</span></span
					>
				</label>
				<textarea
					v-if="question.custom !== false"
					v-model="custom[index]"
					:aria-label="`${question.header}: ${$t('aiChatUi.agentQuestion.custom')}`"
					:placeholder="$t('aiChatUi.agentQuestion.custom')"
					maxlength="10000"
					rows="2"
					class="textarea textarea-bordered w-full bg-base-100 text-sm text-base-content placeholder:text-base-content/50"
				/>
			</fieldset>
			<p v-if="error" role="alert" class="mb-2 text-sm text-error">{{ error }}</p>
			<button v-if="request.status === 'asked' && !submitted && active" type="submit" class="btn btn-primary btn-sm" :disabled="busy || !complete">
				{{ $t(busy ? 'aiChatUi.agentQuestion.submitting' : 'aiChatUi.agentQuestion.submit') }}
			</button>
			<p v-else-if="!answered" class="text-xs opacity-70" role="status">
				{{
					$t(
						request.status === 'replied' || submitted
							? 'aiChatUi.agentQuestion.replied'
							: request.status === 'rejected'
							? 'aiChatUi.agentQuestion.rejected'
							: 'aiChatUi.agentQuestion.expired'
					)
				}}
			</p>
		</div>
	</form>
</template>

<script setup lang="ts">
import { computed, ref, watch, nextTick } from 'vue';
import { i18n } from '/@/i18n';
import type { AgentQuestion } from '/@/types/knowledge/chat';
import { replyAgentQuestion } from '/@/api/knowledge/chat';

const props = defineProps<{ request: AgentQuestion; active: boolean }>();
const card = ref<HTMLFormElement>();
watch(
	() => props.active && props.request.status === 'asked',
	async (waiting) => {
		if (!waiting) return;
		await nextTick();
		card.value?.scrollIntoView({ block: 'nearest' });
	},
	{ immediate: true, flush: 'post' }
);
const selected = ref<string[][]>(props.request.questions.map(() => []));
const custom = ref<string[]>(props.request.questions.map(() => ''));
const busy = ref(false);
const submitted = ref(false);
const error = ref('');
const expanded = ref(false);
const answered = computed(() => submitted.value || props.request.status === 'replied');
const disabled = computed(() => busy.value || submitted.value || !props.active || props.request.status !== 'asked');
const answers = computed(() =>
	props.request.questions.map((question, index) => {
		const choices = selected.value[index] || [];
		const text = custom.value[index]?.trim();
		if (!text || question.custom === false) return choices;
		return question.multiple ? [...choices, text] : [[...choices, text].join('\n')];
	})
);
const complete = computed(() => answers.value.every((answer) => answer.length > 0));
function select(index: number, label: string, multiple = false) {
	const current = selected.value[index] || [];
	selected.value[index] = multiple ? (current.includes(label) ? current.filter((item) => item !== label) : [...current, label]) : [label];
}
async function submit() {
	if (disabled.value) return;
	if (!complete.value) {
		error.value = i18n.global.t('aiChatUi.agentQuestion.required');
		return;
	}
	busy.value = true;
	error.value = '';
	try {
		await replyAgentQuestion(props.request.id, answers.value);
		submitted.value = true;
	} catch {
		error.value = i18n.global.t('aiChatUi.agentQuestion.failed');
	} finally {
		busy.value = false;
	}
}
</script>
