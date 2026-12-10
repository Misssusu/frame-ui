<template>
	<div class="messages ai-flow-scope">
		<div v-for="(msg, index) in messages" :key="index" class="message" :class="[msg.role]" @contextmenu.prevent="showContextMenu($event, msg, index)">
			<div class="avatar">
				<img :src="msg.role === 'user' ? currentUserAvatar : botAvatar" alt="avatar" />
			</div>
			<div style="width: 100%">
				<!-- 消息时间显示 - 移到content外面 -->
				<div class="time">{{ getMessageTime(msg) }}</div>
				<div class="content">
					<!-- 思考内容区域，添加可折叠功能，默认展开 -->
					<div class="collapsible_wrapper" v-if="msg.reasoning_content">
						<div class="collapsible_tag" @click="toggleContent(index, 'reasoning')">
							<el-icon class="collapsible-icon" :class="{ 'is-rotate': contentVisible[index]?.reasoning !== false }">
								<ArrowDown />
							</el-icon>
							<span> {{ $t('aiFlowMessages.reasoning') }} </span>
						</div>
						<div class="collapsible_content" v-show="contentVisible[index]?.reasoning !== false">
							{{ msg.reasoning_content }}
						</div>
					</div>
					<template v-if="msg.content">
						<div v-html="renderSafeMarkdown(msg.content)"></div>
						<div class="questions" v-if="msg.questions">
							<el-tag v-for="(question, qIndex) in msg.questions" :key="qIndex" type="primary" @click="handleQuestionClick(question.text)">
								{{ question.text }}
							</el-tag>
						</div>
					</template>
					<div v-else-if="msg.nodes" class="collapsible_wrapper">
						<div class="collapsible_tag" @click="toggleContent(index, 'nodes')">
							<el-icon class="collapsible-icon" :class="{ 'is-rotate': contentVisible[index]?.nodes !== false }">
								<ArrowDown />
							</el-icon>
							<span> {{ $t('aiFlowMessages.executionSteps') }} </span>
						</div>
						<div class="collapsible_content" v-show="contentVisible[index]?.nodes !== false">
							<node-list :nodes="msg.nodes" />
						</div>
						<div v-if="msg.result !== undefined && msg.result !== null" v-html="renderSafeMarkdown(msg.result)"></div>
					</div>
					<template v-if="loading && messages.indexOf(msg) === messages.length - 1">
						<div class="typing-indicator">
							<div class="dot"></div>
							<div class="dot"></div>
							<div class="dot"></div>
						</div>
					</template>
				</div>
			</div>
		</div>
		<!-- 右键菜单 -->
		<el-dialog v-model="editDialogVisible" :title="$t('aiFlowMessages.editMessage')" width="50%" :before-close="handleEditDialogClose">
			<el-input v-model="editingContent" type="textarea" :rows="10" :placeholder="$t('aiFlowMessages.enterTheMessage')" />
			<template #footer>
				<span class="dialog-footer">
					<el-button @click="handleEditDialogClose"> {{ $t('aiFlowMessages.cancel') }} </el-button>
					<el-button type="primary" @click="saveEditedMessage"> {{ $t('aiFlowMessages.confirm') }} </el-button>
				</span>
			</template>
		</el-dialog>

		<!-- 自定义右键菜单 -->
		<div v-show="contextMenuVisible" class="context-menu" :style="{ top: contextMenuTop + 'px', left: contextMenuLeft + 'px' }">
			<div class="context-menu-item" @click="copyMessage">
				<el-icon>
					<Document />
				</el-icon>
				<span> {{ $t('aiFlowMessages.copy') }} </span>
			</div>
			<div class="context-menu-item" @click="editMessage">
				<el-icon>
					<Edit />
				</el-icon>
				<span> {{ $t('aiFlowMessages.edit') }} </span>
			</div>
			<div class="context-menu-item" @click="deleteMessage">
				<el-icon>
					<Delete />
				</el-icon>
				<span> {{ $t('aiFlowMessages.delete') }} </span>
			</div>
			<div class="context-menu-item" @click="speakMessage">
				<el-icon>
					<Microphone />
				</el-icon>
				<span> {{ $t('aiFlowMessages.readAloud') }} </span>
			</div>
		</div>
	</div>
</template>

<script setup>
import { i18n } from '/@/i18n';
import { useClipboard, useEventListener } from '@vueuse/core';
// 导入暗色主题样式
import 'highlight.js/styles/atom-one-dark.css';
// 导入Element Plus图标
import { ArrowDown, Document, Edit, Delete, Microphone } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import { onBeforeUnmount, reactive, ref } from 'vue';

import NodeList from '/@/views/knowledge/aiFlow/components/NodeList.vue';
import { dateTimeStr, formatDate } from '/@/utils/formatTime';
import { renderSafeMarkdown } from '/@/views/knowledge/aiFlow/utils/chatMarkdown';

// 定义组件接收的props
defineProps({
	loading: {
		type: Boolean,
		default: false,
	},
	messages: {
		type: Array,
		required: true,
	},
	currentUserAvatar: {
		type: String,
		default: '/img/chat/icon.png',
	},
	botAvatar: {
		type: String,
		default: '/img/chat/chatgpt.png',
	},
});

// 定义组件触发的事件
const emit = defineEmits(['item-click', 'change']);

// 使用reactive创建响应式对象，用于跟踪内容的显示状态
const contentVisible = reactive({});

// 右键菜单相关状态
const contextMenuVisible = ref(false);
const contextMenuTop = ref(0);
const contextMenuLeft = ref(0);
const currentMessage = ref(null);
const currentMessageIndex = ref(-1);

// 编辑对话框相关状态
const editDialogVisible = ref(false);
const editingContent = ref('');

/**
 * 切换内容的显示/隐藏状态
 * @param {number} index - 消息索引
 * @param {string} type - 内容类型 ('reasoning' 或 'nodes')
 */
const toggleContent = (index, type) => {
	if (!contentVisible[index]) {
		contentVisible[index] = {};
	}
	contentVisible[index][type] = contentVisible[index][type] === false ? true : false;
};

/**
 * 获取消息的时间
 * @param {Object} msg - 消息对象
 * @returns {string} - 格式化后的时间字符串
 */
const getMessageTime = (msg) => {
	const date = msg.time ? new Date(msg.time) : new Date();
	return Number.isNaN(date.getTime()) ? '' : formatDate(date, dateTimeStr);
};

/**
 * 显示右键菜单
 * @param {Event} event - 鼠标事件对象
 * @param {Object} msg - 消息对象
 * @param {number} index - 消息索引
 */
const showContextMenu = (event, msg, index) => {
	// 阻止默认右键菜单
	event.preventDefault();
	// 设置菜单位置
	contextMenuTop.value = event.clientY;
	contextMenuLeft.value = event.clientX;
	// 保存当前消息和索引
	currentMessage.value = msg;
	currentMessageIndex.value = index;
	// 显示菜单
	contextMenuVisible.value = true;
};

/**
 * 隐藏右键菜单
 */
const hideContextMenu = () => {
	contextMenuVisible.value = false;
};

const { copy: copyToClipboard } = useClipboard({ legacy: true });

/**
 * 复制消息内容到剪贴板
 */
const copyMessage = async () => {
	if (!currentMessage.value) return;

	// 获取要复制的文本内容
	const textToCopy = currentMessage.value.content || currentMessage.value.reasoning_content || currentMessage.value.result || '';

	try {
		await copyToClipboard(textToCopy);
		ElMessage.success(i18n.global.t('aiFlowMessages.copied'));
	} catch (err) {
		ElMessage.error(i18n.global.t('aiFlowMessages.copyFailedDescription') + err);
	}

	// 隐藏菜单
	hideContextMenu();
};

/**
 * 打开编辑对话框
 */
const editMessage = () => {
	if (!currentMessage.value) return;

	// 设置编辑内容
	editingContent.value = currentMessage.value.content || currentMessage.value.reasoning_content || currentMessage.value.result || '';

	// 显示编辑对话框
	editDialogVisible.value = true;

	// 隐藏菜单
	hideContextMenu();
};

/**
 * 关闭编辑对话框
 */
const handleEditDialogClose = () => {
	editDialogVisible.value = false;
	editingContent.value = '';
};

/**
 * 保存编辑后的消息
 */
const saveEditedMessage = () => {
	if (currentMessageIndex.value === -1 || !currentMessage.value) return;

	emit('change', {
		type: 'update',
		index: currentMessageIndex.value,
		content: editingContent.value,
		time: new Date().toISOString(),
	});

	// 关闭对话框
	handleEditDialogClose();

	ElMessage.success(i18n.global.t('aiFlowMessages.messageUpdated'));
};

/**
 * 删除消息
 */
const deleteMessage = () => {
	if (currentMessageIndex.value === -1) return;

	emit('change', {
		type: 'delete',
		index: currentMessageIndex.value,
	});

	// 隐藏菜单
	hideContextMenu();

	ElMessage.success(i18n.global.t('aiFlowMessages.messageDeleted'));
};

/**
 * 使用浏览器API朗读消息
 */
const speakMessage = () => {
	if (!currentMessage.value) return;

	// 获取要朗读的文本
	const textToSpeak = currentMessage.value.content || currentMessage.value.reasoning_content || currentMessage.value.result || '';

	// 检查浏览器是否支持语音合成
	if ('speechSynthesis' in window) {
		// 创建语音合成实例
		const utterance = new SpeechSynthesisUtterance(textToSpeak);

		// 设置语音属性
		utterance.lang = 'zh-CN'; // 设置语言为中文
		utterance.rate = 1.0; // 设置语速
		utterance.pitch = 1.0; // 设置音调

		// 开始朗读
		window.speechSynthesis.speak(utterance);

		ElMessage.success(i18n.global.t('aiFlowMessages.readingTheMessageAloud'));
	} else {
		ElMessage.error(i18n.global.t('aiFlowMessages.yourBrowserDoesNotSupportSpeechSynthesis'));
	}

	// 隐藏菜单
	hideContextMenu();
};

/**
 * 处理问题点击事件
 * @param {string} text - 问题文本
 */
const handleQuestionClick = (text) => {
	emit('item-click', text);
};

// 点击页面其他区域时隐藏右键菜单
useEventListener(document, 'click', () => {
	hideContextMenu();
});

onBeforeUnmount(() => {
	window.speechSynthesis?.cancel();
});
</script>

<style scoped lang="scss">
// 可折叠内容区域通用样式
.collapsible_wrapper {
	overflow: hidden;
}

.collapsible_tag {
	display: inline-flex;
	align-items: center;
	padding: 0px 8px;
	background-color: #f0f0f0;
	border-radius: 4px;
	cursor: pointer;
	user-select: none;
	transition: all 0.2s;
	border: 1px solid #e0e0e0;
	margin-bottom: 6px;

	&:hover {
		background-color: #e8e8e8;
		border-color: #d0d0d0;
	}

	.collapsible-icon {
		margin-right: 6px;
		transition: transform 0.3s;
		font-size: 12px;
		color: #909399;

		&.is-rotate {
			transform: rotate(180deg);
		}
	}

	span {
		font-size: 12px;
		color: #606266;
		font-weight: 500;
	}
}

.collapsible_content {
	position: relative;
	margin: 5px 0;
	padding: 0px 12px;
	box-sizing: border-box;
	font-size: 13px;
	&:before {
		position: absolute;
		top: 0;
		left: 0;
		content: ' ';
		height: 100%;
		width: 2px;
		background-color: #e5e5e5;
	}
}

// 右键菜单样式
.context-menu {
	position: fixed;
	z-index: 9999;
	background: white;
	border-radius: 4px;
	box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.1);
	padding: 5px 0;
	min-width: 120px;
}

.context-menu-item {
	padding: 8px 16px;
	cursor: pointer;
	display: flex;
	align-items: center;
	transition: background-color 0.3s;

	&:hover {
		background-color: #f5f7fa;
	}

	.el-icon {
		margin-right: 8px;
		font-size: 16px;
	}

	span {
		font-size: 14px;
	}
}

:deep(pre) {
	background-color: #282c34; // Atom One Dark 背景色
	border-radius: 6px;
	padding: 16px;
	overflow: auto;
	font-size: 14px;
	line-height: 1.45;
	margin-bottom: 16px;
	box-shadow: 0 2px 4px rgba(0, 0, 0, 0.2);
}

:deep(code) {
	font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', Menlo, Courier, monospace;
	padding: 0.2em 0.4em;
	margin: 0;
	font-size: 85%;
	background-color: #3a404b; // Atom One Dark 次要背景色
	color: #abb2bf; // Atom One Dark 文本颜色
	border-radius: 3px;
}

:deep(pre code) {
	padding: 0;
	margin: 0;
	font-size: 100%;
	word-break: normal;
	white-space: pre;
	background: transparent;
	border: 0;
	color: #abb2bf; // Atom One Dark 文本颜色
}

// 添加代码块的滚动条样式
:deep(pre)::-webkit-scrollbar {
	width: 8px;
	height: 8px;
}

:deep(pre)::-webkit-scrollbar-thumb {
	background: #3a404b;
	border-radius: 4px;
}

:deep(pre)::-webkit-scrollbar-track {
	background: #282c34;
	border-radius: 4px;
}
</style>
