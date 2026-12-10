<template>
	<div ref="editorContainer" class="code-editor">
		<textarea ref="textarea" v-show="false"></textarea>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import { ref, onMounted, onBeforeUnmount, watch, type PropType } from 'vue';
import CodeMirror from 'codemirror';
import 'codemirror/lib/codemirror.css';
// 主题
import 'codemirror/theme/idea.css';
import 'codemirror/theme/nord.css';
import 'codemirror/theme/xq-light.css';
import 'codemirror/mode/clike/clike';
import 'codemirror/mode/javascript/javascript';
import 'codemirror/addon/display/autorefresh';
// 搜索
import 'codemirror/addon/scroll/annotatescrollbar.js';
import 'codemirror/addon/search/matchesonscrollbar.js';
import 'codemirror/addon/search/match-highlighter.js';
import 'codemirror/addon/search/jump-to-line.js';
import 'codemirror/addon/dialog/dialog.js';
import 'codemirror/addon/dialog/dialog.css';
import 'codemirror/addon/search/searchcursor.js';
import 'codemirror/addon/search/search.js';
// 折叠
import 'codemirror/addon/fold/foldgutter.css';
import 'codemirror/addon/fold/foldcode';
import 'codemirror/addon/fold/foldgutter';
import 'codemirror/addon/fold/brace-fold';
import 'codemirror/addon/fold/comment-fold';
// hint 补全
import 'codemirror/addon/hint/show-hint.js';
import 'codemirror/addon/hint/show-hint.css';
import { validatejson, validatenull } from '../utils/validate';
import { ElMessage } from 'element-plus';

// 定义组件属性
const props = defineProps({
	modelValue: {
		type: String,
		required: true,
		default: '',
	},
	height: {
		type: String,
		required: true,
		default: '450px',
	},
	mode: {
		type: String,
		default: 'javascript',
	},
	theme: {
		type: String,
		default: 'idea',
	},
	readonly: {
		type: Boolean,
		default: false,
	},
	lineNumbers: {
		type: Boolean,
		default: true,
	},
	json: {
		type: Boolean,
		default: false,
	},
	variables: {
		type: Array as PropType<{ name?: string }[]>,
		default: () => [],
	},
});

// 定义事件
const emit = defineEmits(['update:modelValue']);

// 定义DOM引用
const editorContainer = ref<HTMLDivElement | null>(null);
const textarea = ref<HTMLTextAreaElement | null>(null);
// 编辑器实例
let editor: any = null;
// 未聚焦过的编辑器光标停在开头，插入变量时改为追加到末尾
let hasFocused = false;

// 纯文本 JSON 格式化（不做 HTML 转义）
const formatJson = (str: string): string => {
	try {
		if (validatenull(str)) return '';
		return JSON.stringify(JSON.parse(str), null, 2);
	} catch {
		return str;
	}
};

// 格式化代码方法
const prettyCode = () => {
	if (props.json && editor) {
		const val = editor.getValue();
		if (validatenull(val)) {
			ElMessage.warning(i18n.global.t('aiFlowMessages.enterDataFirst'));
			return;
		}
		if (!validatejson(val)) {
			ElMessage.warning(i18n.global.t('aiFlowMessages.invalidJsonData'));
			return;
		}
		editor.setValue(formatJson(val));
	}
};

// $变量补全 hint 函数
const variableHint = (cm: any) => {
	const cursor = cm.getCursor();
	const line = cm.getLine(cursor.line);
	// 从光标往前找 $ 位置
	let start = cursor.ch;
	while (start > 0 && line[start - 1] !== '$' && /\S/.test(line[start - 1])) {
		start--;
	}
	if (start === 0 && line[0] !== '$') return null;

	const atPos = start - 1;
	const typed = line.slice(start, cursor.ch).toLowerCase();

	const list = props.variables
		.filter((v) => v.name && v.name.toLowerCase().includes(typed))
		.map((v) => ({
			text: '${' + v.name + '}',
			displayText: v.name,
		}));

	if (list.length === 0) return null;

	return {
		list,
		from: { line: cursor.line, ch: atPos },
		to: cursor,
	};
};

// 组件挂载后初始化编辑器
onMounted(() => {
	editor = CodeMirror.fromTextArea(textarea.value, {
		mode: props.mode,
		theme: props.theme,
		readOnly: props.readonly,
		autoRefresh: true,
		lineNumbers: props.lineNumbers,
		lineWrapping: true,
		tabSize: 2,
		foldGutter: true,
		gutters: props.lineNumbers ? ['CodeMirror-linenumbers', 'CodeMirror-foldgutter', 'CodeMirror-lint-markers'] : [],
		extraKeys: {
			// 绑定快捷键 Ctrl-F / Cmd-F 开启搜索
			'Ctrl-F': 'findPersistent',
			'Cmd-F': 'findPersistent',
			// 如果需要，您还可以添加 "Ctrl-R"/"Cmd-R" 绑定替换功能
			'Ctrl-R': 'replace',
			'Cmd-R': 'replace',
		},
	});

	editor.on('focus', () => {
		hasFocused = true;
	});

	// 设置高度
	editor.setSize('auto', props.height);

	// 设置文本
	const editorValue = props.json ? formatJson(props.modelValue) : props.modelValue;
	editor.setValue(editorValue);

	// 监听变化 + $变量补全触发
	editor.on('change', (_cm: any, change: any) => {
		emit('update:modelValue', editor.getValue());

		// 用户输入含 $ 且有可用变量时，触发补全
		if (props.variables.length > 0 && change.origin === '+input' && change.text.some((t: string) => t.includes('$'))) {
			setTimeout(() => {
				editor?.showHint({
					hint: variableHint,
					completeSingle: false,
					container: editorContainer.value || undefined,
				});
			}, 0);
		}
	});
});

// 监听属性变化
watch(
	() => props.modelValue,
	(newVal) => {
		if (editor && newVal !== editor.getValue()) {
			const editorValue = props.json ? formatJson(props.modelValue) : props.modelValue;
			editor.setValue(editorValue);
		}
	}
);

watch(
	() => props.height,
	(newHeight) => {
		if (editor) {
			editor.setSize('auto', newHeight);
		}
	}
);

// 组件卸载时销毁编辑器实例，防止内存泄漏
onBeforeUnmount(() => {
	if (editor) {
		editor.toTextArea();
		editor = null;
	}
});

// 在光标处插入文本，供"插入变量"使用
const insertText = (text: string) => {
	if (!editor || props.readonly) return;
	if (!hasFocused) editor.setCursor({ line: editor.lastLine(), ch: editor.getLine(editor.lastLine()).length });
	editor.replaceSelection(text);
	editor.focus();
};

// 暴露方法给父组件
defineExpose({
	prettyCode,
	insertText,
});
</script>

<style scoped>
.code-editor {
	line-height: 1.2 !important;
	position: relative;
	width: calc(100% - 4px);
	height: 100%;
	border: 1px solid #ccc; /* 添加边框样式 */
}

.code-editor :deep(.CodeMirror-hints) {
	z-index: 20;
	padding: 4px 0;
	border: 1px solid #dcdfe6;
	border-radius: 4px;
	box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
	font-size: 13px;
}

.code-editor :deep(.CodeMirror-hint) {
	padding: 4px 12px;
	color: #606266;
}

.code-editor :deep(.CodeMirror-hint-active) {
	background: #ecf5ff;
	color: #409eff;
}
</style>
