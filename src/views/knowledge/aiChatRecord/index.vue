<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="$t('aiChatRecordUi.knowledgeBaseName')" prop="title">
						<el-select class="!w-[150px]" :placeholder="$t('aiChatRecordUi.selectAKnowledgeBase')" v-model="state.queryForm.datasetId">
							<el-option :key="index" :label="item.name" :value="item.id" v-for="(item, index) in datasetList">
								{{ item.name }}
							</el-option>
						</el-select>
					</el-form-item>
					<el-form-item :label="$t('aiChatRecordUi.question')" prop="questionText">
						<el-input :placeholder="$t('aiChatRecordUi.enterAQuestion')" v-model="state.queryForm.questionText" />
					</el-form-item>
					<el-form-item :label="$t('aiChatRecordUi.annotation')" prop="standardFlag">
						<el-select class="!w-[150px]" v-model="state.queryForm.standardFlag" :placeholder="$t('aiChatRecordUi.annotationStatus')">
							<el-option v-for="item in yes_no_type" :key="item.value" :label="item.label" :value="item.value" />
						</el-select>
					</el-form-item>
					<el-form-item :label="$t('aiChatRecordUi.callResult')" prop="llmFlag">
						<el-select class="!w-[150px]" v-model="state.queryForm.llmFlag" :placeholder="$t('aiChatRecordUi.selectACallResult')">
							<el-option v-for="item in LLM_USE_STATUS" :key="item.value" :label="item.label" :value="item.value" />
						</el-select>
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList">{{ $t('aiChatRecordUi.search') }}</el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ $t('aiChatRecordUi.reset') }}</el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button
						plain
						:disabled="multiple"
						icon="Delete"
						type="primary"
						v-auth="'knowledge_aiChatRecord_del'"
						@click="handleDelete(selectObjs)"
						>{{ $t('aiChatRecordUi.delete') }}</el-button
					>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiChatRecord_export'"
						@exportExcel="exportExcel"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					></right-toolbar>
				</div>
			</el-row>

			<splitpanes>
				<pane size="65">
					<el-table
						:data="state.dataList"
						v-loading="state.loading"
						border
						:cell-style="tableStyle.cellStyle"
						:header-cell-style="tableStyle.headerCellStyle"
						@selection-change="selectionChangHandle"
						@row-click="rowClickHandle"
						@sort-change="sortChangeHandle"
					>
						<el-table-column type="selection" width="40" align="center" />
						<el-table-column type="index" label="#" width="50" />
						<el-table-column width="150" prop="datasetName" :label="$t('aiChatRecordUi.knowledgeBase')" show-overflow-tooltip />
						<el-table-column width="100" prop="username" :label="$t('aiChatRecordUi.userIdentifier')" show-overflow-tooltip />
						<el-table-column prop="questionText" :label="$t('aiChatRecordUi.question')" show-overflow-tooltip />
						<el-table-column width="100" prop="standardFlag" :label="$t('aiChatRecordUi.annotated')" show-overflow-tooltip>
							<template #default="scope">
								<dict-tag :options="yes_no_type" :value="scope.row.standardFlag"></dict-tag>
							</template>
						</el-table-column>
						<el-table-column width="100" prop="llmFlag" :label="$t('aiChatRecordUi.callResult')" show-overflow-tooltip>
							<template #default="scope">
								<dict-tag :options="LLM_USE_STATUS" :value="scope.row.llmFlag"></dict-tag>
							</template>
						</el-table-column>
					</el-table>
					<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
				</pane>
				<pane size="35">
					<div class="flex items-center justify-center h-full pl-4 bg-slate-50/30 dark:bg-gray-900/30">
						<div class="mx-auto w-full max-w-[580px] h-full">
							<div
								v-if="!selectRow.recordId"
								class="flex flex-col items-center justify-center h-full p-8 bg-white dark:bg-gray-800 border shadow-lg rounded-2xl border-slate-200/60 dark:border-gray-700 shadow-slate-100/50 dark:shadow-gray-900/50 backdrop-blur-sm"
							>
								<div
									class="flex items-center justify-center w-16 h-16 mb-6 border bg-gradient-to-br from-indigo-50 to-blue-50 dark:from-indigo-900/30 dark:to-blue-900/30 rounded-2xl border-indigo-100/50 dark:border-indigo-800/50"
								>
									<svg class="w-8 h-8 text-indigo-400 dark:text-indigo-500" fill="none" stroke="currentColor" viewBox="0 0 24 24">
										<path
											stroke-linecap="round"
											stroke-linejoin="round"
											stroke-width="1.5"
											d="M9 12h6m-6 4h6m2 5H7a2 2 0 01-2-2V5a2 2 0 012-2h5.586a1 1 0 01.707.293l5.414 5.414a1 1 0 01.293.707V19a2 2 0 01-2 2z"
										></path>
									</svg>
								</div>
								<div class="text-center">
									<h3 class="mb-2 text-lg font-semibold text-slate-700 dark:text-gray-200">{{ $t('aiChatRecordUi.selectARecord') }}</h3>
									<p class="text-sm text-slate-500 dark:text-gray-400">{{ $t('aiChatRecordUi.selectAConversationRecordFromTheListOnThe') }}</p>
								</div>
							</div>
							<template v-else>
								<div
									class="h-full overflow-hidden bg-white dark:bg-gray-800 border shadow-lg rounded-2xl border-slate-200/60 dark:border-gray-700 shadow-slate-100/50 dark:shadow-gray-900/50 backdrop-blur-sm"
								>
									<!-- 顶部标注切换区域（状态1-已使用） -->
									<div
										class="sticky top-0 z-20 flex items-center justify-between px-6 py-4 border-b bg-gradient-to-r from-blue-500/5 to-indigo-500/5 dark:from-blue-900/20 dark:to-indigo-900/20 backdrop-blur-md border-blue-100/50 dark:border-blue-800/50"
										v-if="selectRow.llmFlag === '1'"
									>
										<div class="flex items-center space-x-3">
											<div class="relative">
												<div
													class="w-3 h-3 rounded-full bg-gradient-to-r from-blue-500 to-indigo-500 dark:from-blue-400 dark:to-indigo-400 animate-pulse"
												></div>
												<div
													class="absolute inset-0 w-3 h-3 rounded-full bg-gradient-to-r from-blue-500 to-indigo-500 dark:from-blue-400 dark:to-indigo-400 animate-ping opacity-20"
												></div>
											</div>
											<span
												class="text-lg font-bold text-transparent bg-gradient-to-r from-blue-600 to-indigo-600 dark:from-blue-400 dark:to-indigo-400 bg-clip-text"
												>{{ $t('aiChatRecordUi.aiAnnotation') }}</span
											>
										</div>
										<div
											class="flex items-center px-4 py-2 space-x-4 border rounded-full bg-white/60 dark:bg-gray-700/60 border-blue-100/50 dark:border-blue-800/50 backdrop-blur-sm"
										>
											<label class="text-sm font-medium cursor-pointer select-none text-slate-700 dark:text-gray-200">{{
												$t('aiChatRecordUi.markAsCorrectAnswer')
											}}</label>
											<el-switch
												v-model="selectRow.standardFlag"
												@change="editHandle"
												:active-value="'1'"
												:inactive-value="'0'"
												class="scale-110 drop-shadow-sm"
											></el-switch>
										</div>
									</div>

									<!-- 用量受限提示区域（状态3） -->
									<div
										class="sticky top-0 z-20 flex items-center px-6 py-4 border-b bg-gradient-to-r from-orange-50/80 to-yellow-50/80 dark:from-orange-900/20 dark:to-yellow-900/20 backdrop-blur-md border-orange-200/50 dark:border-orange-800/50"
										v-if="selectRow.llmFlag === '3'"
									>
										<div class="flex items-center space-x-3">
											<div class="flex items-center justify-center w-10 h-10 rounded-full bg-orange-100 dark:bg-orange-900/30">
												<svg class="w-5 h-5 text-orange-600 dark:text-orange-400" fill="none" stroke="currentColor" viewBox="0 0 24 24">
													<path
														stroke-linecap="round"
														stroke-linejoin="round"
														stroke-width="2"
														d="M12 9v2m0 4h.01m-6.938 4h13.856c1.54 0 2.502-1.667 1.732-3L13.732 4c-.77-1.333-2.694-1.333-3.464 0L3.34 16c-.77 1.333.192 3 1.732 3z"
													></path>
												</svg>
											</div>
											<div class="flex-1">
												<h3 class="text-base font-bold text-orange-700 dark:text-orange-400">{{ $t('aiChatRecordUi.usageLimitReached') }}</h3>
												<p class="text-sm text-orange-600 dark:text-orange-500 mt-1">
													{{ $t('aiChatRecordUi.yourAccountReachedItsCallLimitContactAnAdministrator') }}
												</p>
											</div>
										</div>
									</div>

									<!-- 调用失败提示区域（状态9） -->
									<div
										class="sticky top-0 z-20 flex items-center px-6 py-4 border-b bg-gradient-to-r from-red-50/80 to-pink-50/80 dark:from-red-900/20 dark:to-pink-900/20 backdrop-blur-md border-red-200/50 dark:border-red-800/50"
										v-if="selectRow.llmFlag === '9'"
									>
										<div class="flex items-center space-x-3">
											<div class="flex items-center justify-center w-10 h-10 rounded-full bg-red-100 dark:bg-red-900/30">
												<svg class="w-5 h-5 text-red-600 dark:text-red-400" fill="none" stroke="currentColor" viewBox="0 0 24 24">
													<path
														stroke-linecap="round"
														stroke-linejoin="round"
														stroke-width="2"
														d="M10 14l2-2m0 0l2-2m-2 2l-2-2m2 2l2 2m7-2a9 9 0 11-18 0 9 9 0 0118 0z"
													></path>
												</svg>
											</div>
											<div class="flex-1">
												<h3 class="text-base font-bold text-red-700 dark:text-red-400">{{ $t('aiChatRecordUi.modelCallFailed') }}</h3>
												<p class="text-sm text-red-600 dark:text-red-500 mt-1">
													{{ $t('aiChatRecordUi.theModelResponseIsAbnormalCheckTheNetworkOr') }}
												</p>
											</div>
										</div>
									</div>

									<!-- 内容区域 -->
									<div class="h-full overflow-auto">
										<div class="p-2 space-y-8">
											<!-- 用户提问区域 -->
											<div class="relative group">
												<div v-if="selectRow.llmFlag === '2'" class="relative">
													<div
														class="p-6 transition-all duration-300 border shadow-sm bg-gradient-to-br from-white to-slate-50/30 dark:from-gray-800 dark:to-gray-900/30 rounded-2xl border-slate-200/50 dark:border-gray-700/50 hover:shadow-md hover:border-slate-300/50 dark:hover:border-gray-600/50"
													>
														<div
															class="leading-relaxed prose-sm prose max-w-none text-slate-700 dark:text-gray-300"
															v-html="matchResult"
															@click="handleChildClick"
														/>
													</div>
												</div>
												<div v-else class="relative">
													<div
														class="p-6 transition-all duration-300 border shadow-sm bg-gradient-to-br from-blue-50/30 to-indigo-50/30 dark:from-blue-900/20 dark:to-indigo-900/20 rounded-2xl border-blue-200/50 dark:border-blue-800/50 hover:shadow-md hover:border-blue-300/50 dark:hover:border-blue-700/50 hover:bg-gradient-to-br hover:from-blue-50/50 hover:to-indigo-50/50 dark:hover:from-blue-900/30 dark:hover:to-indigo-900/30"
													>
														<div class="leading-relaxed prose-sm prose max-w-none text-slate-800 dark:text-gray-200 font-medium">
															{{ selectRow.questionText }}
														</div>
													</div>
													<div class="absolute top-2 right-2 opacity-0 group-hover:opacity-100 transition-opacity duration-200">
														<div
															class="flex items-center px-2 py-1 text-xs font-medium text-blue-600 dark:text-blue-400 bg-blue-50/80 dark:bg-blue-900/60 rounded-full border border-blue-200/50 dark:border-blue-800/50 backdrop-blur-sm"
														>
															<svg class="w-3 h-3 mr-1" fill="none" stroke="currentColor" viewBox="0 0 24 24">
																<path
																	stroke-linecap="round"
																	stroke-linejoin="round"
																	stroke-width="2"
																	d="M8.228 9c.549-1.165 2.03-2 3.772-2 2.21 0 4 1.343 4 3 0 1.4-1.278 2.575-3.006 2.907-.542.104-.994.54-.994 1.093m0 3h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z"
																></path></svg
															>{{ $t('aiChatRecordUi.question') }}
														</div>
													</div>
												</div>
											</div>

											<!-- 大模型答案区域 -->
											<div class="relative group">
												<div class="flex items-center mb-5 space-x-3">
													<div class="relative">
														<div
															class="flex items-center justify-center w-10 h-10 border shadow-sm bg-gradient-to-br from-blue-50 to-indigo-50 dark:from-blue-900/30 dark:to-indigo-900/30 rounded-xl border-blue-100/50 dark:border-blue-800/50"
														>
															<svg class="w-5 h-5 text-blue-600 dark:text-blue-400" fill="none" stroke="currentColor" viewBox="0 0 24 24">
																<path
																	stroke-linecap="round"
																	stroke-linejoin="round"
																	stroke-width="2"
																	d="M9.663 17h4.673M12 3v1m6.364 1.636l-.707.707M21 12h-1M4 12H3m3.343-5.657l-.707-.707m2.828 9.9a5 5 0 117.072 0l-.548.547A3.374 3.374 0 0014 18.469V19a2 2 0 11-4 0v-.531c0-.895-.356-1.754-.988-2.386l-.548-.547z"
																></path>
															</svg>
														</div>
														<div
															class="absolute w-3 h-3 border-2 border-white dark:border-gray-800 rounded-full shadow-sm -top-1 -right-1 bg-blue-400"
														></div>
													</div>
													<div class="flex items-center space-x-3">
														<div>
															<h3 class="text-lg font-bold text-slate-800 dark:text-gray-200">{{ $t('aiChatRecordUi.aiAnswer') }}</h3>
														</div>
														<div
															class="flex items-center px-3 py-1 border rounded-full bg-gradient-to-r from-blue-50 to-indigo-50 dark:from-blue-900/30 dark:to-indigo-900/30 border-blue-100/50 dark:border-blue-800/50"
														>
															<svg class="w-3 h-3 text-blue-500 dark:text-blue-400 mr-1.5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
																<path
																	stroke-linecap="round"
																	stroke-linejoin="round"
																	stroke-width="2"
																	d="M13 16h-1v-4h-1m1-4h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z"
																></path>
															</svg>
															<span class="text-xs font-medium text-blue-600 dark:text-blue-400">{{ $t('aiChatRecordUi.markdownSupported') }}</span>
														</div>
													</div>
												</div>

												<div
													class="overflow-hidden transition-all duration-300 border shadow-sm bg-gradient-to-br from-white to-slate-50/30 dark:from-gray-800 dark:to-gray-900/30 rounded-2xl border-slate-200/50 dark:border-gray-700/50 hover:shadow-md hover:border-slate-300/50 dark:hover:border-gray-600/50"
												>
													<ai-editor
														v-model="selectRow.answerText"
														output="text"
														:hide-menubar="true"
														:hide-toolbar="true"
														:placeholder="$t('aiChatRecordUi.aiAnswersAppearHereMarkdownIsSupported')"
														:minHeight="480"
														class="bg-transparent border-0"
													/>
												</div>
											</div>
										</div>

										<!-- 底部渐变遮罩 -->
										<div
											class="sticky bottom-0 h-6 pointer-events-none bg-gradient-to-t from-white via-white/80 to-transparent dark:from-gray-800 dark:via-gray-800/80"
										></div>
									</div>
								</div>
							</template>
						</div>
					</div>
				</pane>
			</splitpanes>
		</div>
	</div>
</template>

<script setup lang="ts" name="systemAiChatRecord">
import { i18n } from '/@/i18n';

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs, putObj } from '/@/api/knowledge/aiChatRecord';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { useDict } from '/@/hooks/dict';
import { fetchDataList } from '/@/api/knowledge/aiDataset';
import { addObj, getObj, testObj } from '/@/api/admin/sensitive';
import AiEditor from '/@/components/AiEditor/index.vue';

// 定义查询字典
const { yes_no_type } = useDict('yes_no_type');

// 定义调用结果枚举（前端写死）
const LLM_USE_STATUS = [
	{
		value: '0',
		get label() {
			return i18n.global.t('aiChatRecordUi.notUsed');
		},
		type: 'info',
	},
	{
		value: '1',
		get label() {
			return i18n.global.t('aiChatRecordUi.used');
		},
		type: 'success',
	},
	{
		value: '2',
		get label() {
			return i18n.global.t('aiChatRecordUi.sensitiveWord');
		},
		type: 'warning',
	},
	{
		value: '3',
		get label() {
			return i18n.global.t('aiChatRecordUi.usageLimited');
		},
		type: 'danger',
	},
	{
		value: '4',
		get label() {
			return i18n.global.t('aiChatRecordUi.noMatch');
		},
		type: 'danger',
	},
	{
		value: '9',
		get label() {
			return i18n.global.t('aiChatRecordUi.failed');
		},
		type: 'danger',
	},
];

// 定义变量内容
const matchResult = ref();

const selectRow = reactive({
	recordId: '',
	answerText: '',
	questionText: '',
	standardFlag: 0,
	qdrantId: '',
	llmFlag: '' as '0' | '1' | '2' | '3' | '4' | '9',
});

// 搜索变量
const queryRef = ref();
const showSearch = ref(true);
// 多选变量
const selectObjs = ref([]) as any;
const multiple = ref(true);

const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {},
	pageList: fetchList,
	descs: ['create_time'],
});

//  table hook
const { getDataList, currentChangeHandle, sizeChangeHandle, sortChangeHandle, downBlobFile, tableStyle } = useTable(state);

// 清空搜索条件
const resetQuery = () => {
	// 清空搜索条件
	queryRef.value?.resetFields();
	// 清空多选
	selectObjs.value = [];
	getDataList();
};

// 导出excel
const exportExcel = () => {
	downBlobFile('/knowledge/aiChatRecord/export', { ...state.queryForm, ids: selectObjs.value }, 'aiChatRecord.xlsx');
};

// 多选事件
const selectionChangHandle = (objs: { recordId: string }[]) => {
	selectObjs.value = objs.map(({ recordId }) => recordId);
	multiple.value = !objs.length;
};

const datasetList = ref<Array<{ id: string; name: string }>>([]);
const getDatasetList = async () => {
	const { data } = await fetchDataList();
	datasetList.value = data;
};

// 删除操作
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(i18n.global.t('aiChatRecordUi.thisActionPermanentlyDeletes'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(i18n.global.t('aiChatRecordUi.deleted'));
	} catch (err: any) {
		getDataList();
		useMessage().error(err.msg);
	}
};

// 表格行点击
const rowClickHandle = async (row: any) => {
	Object.assign(selectRow, row);

	if (row.llmFlag === '2') {
		const { data } = await testObj({ sensitiveWord: row.questionText });
		// 要处理的字符串
		matchResult.value = row.questionText;
		// 遍历关键词数组，并进行替换
		data.forEach((word: string) => {
			let regex = new RegExp(word, 'g');
			matchResult.value = matchResult.value.replace(
				regex,
				`
<div class="tooltip tooltip-open tooltip-bottom" data-tip="${i18n.global.t('aiChatRecordUi.addToAllowlist')}">
  <a class="link link-error" @click="$emit('click-child')">${word}</a>
</div>
`
			);
		});
	}
};

const editHandle = async () => {
	putObj(selectRow)
		.then(() => {
			getDataList();
			useMessage().success(i18n.global.t('aiChatRecordUi.operationComplete'));
			getDataList();
		})
		.catch((err: any) => {
			useMessage().error(err.msg);
		});
};

const handleChildClick = async (event: any) => {
	try {
		if (event.target.tagName.toLowerCase() === 'a' && event.target.classList.contains('link-error')) {
			const { data } = await getObj({ sensitiveWord: event.target.innerText, sensitiveType: '1' });
			if (data) {
				useMessage().error(i18n.global.t('aiChatRecordUi.theDataAlreadyExistsDoNotAddItAgain'));
				return;
			}
			await addObj({ sensitiveWord: event.target.innerText, sensitiveType: '1' });
			useMessage().success(i18n.global.t('aiChatRecordUi.addedToAllowlist'));
		}
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

onMounted(() => {
	getDatasetList();
});
</script>
