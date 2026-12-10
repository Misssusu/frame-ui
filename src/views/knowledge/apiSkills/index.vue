<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<!-- 顶部工具栏 -->
			<div class="flex items-center gap-3 mb-4 px-4 py-2.5 rounded-xl bg-white dark:bg-[#1d1e1f]">
				<!-- 左侧控件组 -->
				<div class="flex items-center gap-2 shrink-0">
					<el-select
						v-if="isMicro"
						v-model="selectedService"
						:placeholder="t('apiSkillsUi.selectAService')"
						style="width: 180px"
						:loading="servicesLoading"
						@change="handleServiceChange"
					>
						<el-option v-for="svc in services" :key="svc.id" :label="svc.name" :value="svc.id" />
					</el-select>

					<el-input v-model="searchKeyword" :placeholder="t('apiSkillsUi.searchEndpoints')" clearable style="width: 210px" prefix-icon="Search" />

					<!-- HTTP 方法过滤 -->
					<div class="flex items-center gap-1">
						<button
							v-for="m in ['GET', 'POST', 'PUT', 'DELETE']"
							:key="m"
							@click="toggleMethodFilter(m.toLowerCase())"
							class="px-2 py-1 text-[11px] font-bold rounded transition-colors border"
							:class="
								methodFilter.includes(m.toLowerCase())
									? 'bg-blue-500 border-blue-500 text-white'
									: 'bg-transparent border-gray-300 dark:border-gray-600 text-gray-500 dark:text-gray-400 hover:border-gray-400'
							"
						>
							{{ m }}
						</button>
					</div>

					<el-button type="primary" :disabled="selectedEndpoints.length === 0" @click="handleGenerateSkills">
						<span>{{ t('apiSkillsUi.generateSkills') }}</span>
						<span
							v-if="selectedEndpoints.length > 0"
							class="ml-1.5 px-1.5 min-w-[18px] h-[18px] inline-flex items-center justify-center text-xs bg-white/25 rounded-full leading-none"
							>{{ selectedEndpoints.length }}</span
						>
					</el-button>
				</div>

				<!-- 分隔线 -->
				<div v-if="selectedEndpoints.length > 0" class="w-px h-5 bg-blue-100 dark:bg-gray-600 shrink-0" />

				<!-- 已选接口区域（右侧填充剩余空间） -->
				<div v-if="selectedEndpoints.length > 0" class="flex items-center flex-1 min-w-0 gap-2">
					<span class="text-xs font-medium text-blue-400 select-none dark:text-blue-400 shrink-0">{{ t('apiSkillsUi.selected') }}</span>

					<div class="flex items-center gap-1.5 flex-1 min-w-0 flex-wrap">
						<!-- 最多显示前 5 个 -->
						<el-tag
							v-for="ep in visibleSelectedEndpoints"
							:key="ep.endpointKey"
							closable
							size="small"
							type="primary"
							class="cursor-pointer !max-w-[180px] [&>.el-tag\_\_content]:flex [&>.el-tag\_\_content]:items-center [&>.el-tag\_\_content]:overflow-hidden"
							@close.stop="removeSelectedEndpoint(ep)"
							@click="selectEndpoint(ep)"
						>
							<span class="font-semibold tracking-wide shrink-0">{{ ep.method.toUpperCase() }}</span>
							<span class="ml-1 font-mono truncate opacity-75">{{ ep.path }}</span>
						</el-tag>

						<!-- 超出 5 个的折叠指示器 -->
						<el-popover v-if="overflowCount > 0" placement="bottom-start" :width="340" trigger="click" popper-class="!p-0">
							<template #reference>
								<el-tag size="small" type="info" class="cursor-pointer"> +{{ overflowCount }} {{ t('apiSkillsUi.more') }} </el-tag>
							</template>
							<div class="p-3">
								<div class="flex items-center justify-between mb-2.5 pb-2 border-b border-gray-100 dark:border-gray-700">
									<span class="text-xs font-semibold text-gray-500">{{ t('apiSkillsUi.allSelectedEndpoints') }}</span>
									<span class="text-xs text-blue-500">{{ t('apiSkillsUi.total') }} {{ selectedEndpoints.length }} {{ t('apiSkillsUi.items') }}</span>
								</div>
								<div class="pr-1 space-y-1 overflow-y-auto max-h-52">
									<div
										v-for="ep in overflowSelectedEndpoints"
										:key="ep.endpointKey"
										class="flex items-center gap-2 px-2 py-1.5 rounded-lg hover:bg-blue-50 dark:hover:bg-blue-900/20 cursor-pointer group transition-colors"
										@click="selectEndpoint(ep)"
									>
										<span class="shrink-0 text-xs font-bold px-1.5 py-0.5 rounded" :class="ep.methodClass">
											{{ ep.method.toUpperCase() }}
										</span>
										<span class="flex-1 font-mono text-xs text-gray-600 truncate dark:text-gray-300">{{ ep.path }}</span>
										<el-icon class="text-gray-300 transition-colors shrink-0 hover:text-gray-400" @click.stop="removeSelectedEndpoint(ep)">
											<Close />
										</el-icon>
									</div>
								</div>
							</div>
						</el-popover>
					</div>

					<!-- 清空全部 -->
					<el-button text size="small" class="shrink-0 !text-gray-400 hover:!text-gray-600" @click="clearAllSelected">
						{{ t('apiSkillsUi.clear') }}
					</el-button>
				</div>

				<!-- 无选中时的占位提示 -->
				<div v-else class="flex items-center flex-1">
					<span class="text-xs text-gray-300 select-none dark:text-gray-600">{{ t('apiSkillsUi.selectEndpointsOnTheLeftMaximum10') }}</span>
				</div>
			</div>

			<!-- 双栏主体布局 -->
			<div class="flex gap-4 h-[calc(100vh-200px)]">
				<!-- 左栏：接口列表 -->
				<div class="w-[320px] shrink-0 flex flex-col overflow-hidden bg-white dark:bg-[#1d1e1f]">
					<div v-if="apisLoading" class="flex items-center justify-center flex-1 gap-2 text-sm text-blue-400">
						<div class="w-4 h-4 border-2 border-blue-300 rounded-full border-t-blue-500 animate-spin" />
						{{ t('apiSkillsUi.loading') }}
					</div>
					<div v-else-if="!filteredGroups.length" class="flex flex-col items-center justify-center flex-1 gap-2 text-gray-400">
						<div class="flex items-center justify-center w-10 h-10 rounded-full bg-gray-50 dark:bg-gray-800">
							<el-icon size="20" class="text-gray-300"><Document /></el-icon>
						</div>
						<span class="text-sm">{{ isMicro && !selectedService ? t('apiSkillsUi.selectAServiceFirst') : t('apiSkillsUi.noEndpoints') }}</span>
					</div>
					<div v-else class="flex-1 overflow-y-auto">
						<div v-for="group in filteredGroups" :key="group.tag">
							<!-- 分组标题（sticky） -->
							<div
								class="flex items-center gap-2 px-3 py-2 text-xs font-semibold cursor-pointer sticky top-0 z-10 bg-white dark:bg-[#252526] border-b border-gray-100 dark:border-gray-700/60 hover:bg-gray-50 dark:hover:bg-[#2a2a2b] transition-colors"
								@click="toggleTag(group.tag)"
							>
								<el-icon class="text-blue-400 transition-transform duration-200 shrink-0" :class="{ 'rotate-90': expandedTagSet.has(group.tag) }">
									<ArrowRight />
								</el-icon>
								<span class="flex-1 text-gray-800 truncate dark:text-gray-200">{{ group.tag }}</span>
								<span class="px-1.5 py-0.5 rounded-full bg-blue-100/80 dark:bg-blue-900/40 text-blue-500 dark:text-blue-400 text-[11px] leading-none">
									{{ group.endpoints.length }}
								</span>
							</div>

							<!-- 接口条目 -->
							<div v-if="expandedTagSet.has(group.tag)">
								<div
									v-for="ep in group.endpoints"
									:key="ep.endpointKey"
									class="flex items-start gap-2 px-3 py-2.5 cursor-pointer border-b border-gray-50 dark:border-gray-800/60 hover:bg-blue-50/40 dark:hover:bg-[#1e2d3d] transition-colors"
									:class="{
										'bg-blue-50 dark:bg-[#1a3050] border-l-[2px] !border-l-blue-400 dark:!border-l-blue-500': activeEndpointKey === ep.endpointKey,
										'bg-blue-50/40 dark:bg-blue-900/15': selectedEndpointKeySet.has(ep.endpointKey) && activeEndpointKey !== ep.endpointKey,
									}"
									@click="toggleEndpointSelection(ep)"
								>
									<span class="shrink-0 text-[10px] font-bold px-1.5 py-0.5 rounded mt-0.5 leading-none" :class="ep.methodClass">{{
										ep.method.toUpperCase()
									}}</span>
									<div class="flex-1 min-w-0">
										<div class="font-mono text-[11px] text-gray-900 dark:text-gray-100 break-all leading-relaxed">{{ ep.path }}</div>
										<div class="text-gray-500 dark:text-gray-400 text-[11px] mt-0.5 truncate">{{ ep.summary }}</div>
									</div>
									<el-icon v-if="selectedEndpointKeySet.has(ep.endpointKey)" class="shrink-0 text-blue-500 mt-0.5">
										<Check />
									</el-icon>
								</div>
							</div>
						</div>
					</div>
				</div>

				<!-- 右栏：详情编辑 -->
				<div class="flex-1 min-w-0 overflow-auto bg-white dark:bg-[#1d1e1f]">
					<!-- 空状态 -->
					<div v-if="!selectedEndpoint" class="flex flex-col items-center justify-center h-full gap-3">
						<div class="flex items-center justify-center w-16 h-16 rounded-2xl bg-blue-50 dark:bg-blue-950/30">
							<el-icon size="28" class="text-blue-200 dark:text-blue-800"><Document /></el-icon>
						</div>
						<p class="text-sm text-gray-400">{{ t('apiSkillsUi.selectAnEndpointOnTheLeftToStartEditing') }}</p>
					</div>

					<!-- 编辑内容 -->
					<div v-else class="p-5 space-y-5">
						<!-- 接口标题行 -->
						<div class="flex items-center gap-3 pb-4 border-b border-blue-50 dark:border-gray-700/60">
							<span class="px-2 py-1 text-xs font-bold rounded-md shrink-0" :class="selectedEndpoint.methodClass">{{
								selectedEndpoint.method.toUpperCase()
							}}</span>
							<code class="flex-1 min-w-0 font-mono text-sm text-gray-700 truncate dark:text-gray-300">{{ selectedEndpoint.path }}</code>
							<div v-if="savingStatus !== 'idle'" class="flex items-center gap-1 text-xs shrink-0">
								<div v-if="savingStatus === 'saving'" class="w-3 h-3 border border-blue-300 rounded-full border-t-blue-500 animate-spin" />
								<el-icon v-else class="text-blue-500"><Check /></el-icon>
								<span :class="savingStatus === 'saving' ? 'text-blue-400' : 'text-blue-500'">
									{{ savingStatus === 'saving' ? t('apiSkillsUi.saving') : t('apiSkillsUi.saved') }}
								</span>
							</div>
						</div>

						<!-- 接口描述 -->
						<div>
							<div class="flex items-center gap-1.5 mb-2">
								<span class="text-[11px] font-semibold text-gray-400 dark:text-gray-500 uppercase tracking-wider">{{
									t('apiSkillsUi.endpointDescription')
								}}</span>
							</div>
							<el-input v-model="currentApiSummary" :placeholder="getOriginalApiSummary(selectedEndpoint)" @input="handleApiSummaryChange" />
							<p class="mt-1 text-[11px] text-gray-400">{{ t('apiSkillsUi.leaveEmptyToUseTheOriginalSwaggerDescription') }}</p>
						</div>

						<!-- 参数列表 -->
						<div>
							<div class="flex items-center justify-between mb-3">
								<span class="text-[11px] font-semibold text-gray-400 dark:text-gray-500 uppercase tracking-wider">{{
									t('apiSkillsUi.parameterList')
								}}</span>
								<el-button size="small" type="primary" plain @click="handleAddParam">
									<el-icon class="mr-1"><Plus /></el-icon> {{ t('apiSkillsUi.addParameter') }}
								</el-button>
							</div>

							<div
								v-if="flattenedParams.length === 0"
								class="py-8 text-sm text-center text-gray-400 border border-gray-200 border-dashed rounded-lg dark:border-gray-700 bg-gray-50/40 dark:bg-gray-800/10"
							>
								{{ t('apiSkillsUi.noParametersSelectAddParameterToAddOne') }}
							</div>

							<div v-else class="space-y-1.5">
								<div
									v-for="(param, index) in flattenedParams"
									:key="param.key"
									class="flex items-center gap-3 px-3 py-2 transition-colors border border-gray-100 rounded-lg dark:border-gray-700/60 bg-gray-50/20 dark:bg-gray-800/10 hover:border-blue-200 dark:hover:border-blue-800/60"
								>
									<div class="flex items-center gap-1.5 shrink-0 min-w-0">
										<code class="font-mono text-sm font-medium text-blue-600 dark:text-blue-400 shrink-0">{{ getDisplayParamName(param.key) }}</code>
										<el-tag size="small" type="info" class="shrink-0">{{ param.type }}</el-tag>
										<el-tag v-if="param.required" size="small" type="danger" class="shrink-0">{{ t('apiSkillsUi.required') }}</el-tag>
									</div>
									<el-input
										v-model="param.description"
										:placeholder="param.originalDescription || t('apiSkillsUi.noDescription')"
										@input="handleParamDescriptionChange"
										class="flex-1"
										size="small"
									/>
									<el-button size="small" :icon="Delete" circle text type="danger" class="shrink-0" @click="handleDeleteParam(index)" />
								</div>
							</div>
						</div>

						<!-- CURL 预览（折叠） -->
						<div class="overflow-hidden border border-blue-100/60 dark:border-gray-700/60 rounded-xl">
							<el-collapse model-value="curl">
								<el-collapse-item name="curl">
									<template #title>
										<div class="flex items-center gap-2 px-1 text-sm font-medium text-gray-500 dark:text-gray-400">
											<span class="font-mono text-xs text-blue-400">$</span> {{ t('apiSkillsUi.curlPreview') }}
										</div>
									</template>

									<div class="px-4 pb-4 space-y-4">
										<!-- Path 参数 -->
										<div v-if="pathParamFields.length">
											<div class="mb-2 text-[11px] font-semibold text-gray-400 uppercase tracking-wider">{{ t('apiSkillsUi.pathParameters') }}</div>
											<div v-for="param in pathParamFields" :key="param.name" class="flex items-center gap-3 mb-2">
												<label class="font-mono text-sm text-gray-600 truncate w-28 dark:text-gray-300 shrink-0">
													{{ param.name }}<span v-if="param.required" class="text-red-400 ml-0.5">*</span>
												</label>
												<el-input v-model="pathParams[param.name]" size="small" style="max-width: 280px" />
											</div>
										</div>

										<!-- Query 参数 -->
										<div v-if="queryParamFields.length">
											<div class="mb-2 text-[11px] font-semibold text-gray-400 uppercase tracking-wider">{{ t('apiSkillsUi.queryParameters') }}</div>
											<div v-for="param in queryParamFields" :key="param.name" class="flex items-center gap-3 mb-2">
												<label class="font-mono text-sm text-gray-600 truncate w-28 dark:text-gray-300 shrink-0">
													{{ param.name }}<span v-if="param.required" class="text-red-400 ml-0.5">*</span>
												</label>
												<el-input v-model="queryParams[param.name]" size="small" style="max-width: 280px" />
											</div>
										</div>

										<!-- Request Body -->
										<div v-if="showBody">
											<div class="mb-2 text-[11px] font-semibold text-gray-400 uppercase tracking-wider">Request Body (JSON)</div>
											<el-input
												v-model="bodyJson"
												type="textarea"
												:rows="8"
												:placeholder="t('apiSkillsUi.requestBodyJson')"
												class="font-mono text-sm"
											/>
										</div>

										<!-- CURL 输出 -->
										<div>
											<div class="flex items-center justify-between mb-2">
												<span class="text-[11px] font-semibold text-gray-400 uppercase tracking-wider">{{
													t('apiSkillsUi.generatedCurlCommand')
												}}</span>
												<el-button size="small" type="primary" plain @click="handleCopy">{{ t('apiSkillsUi.copy') }}</el-button>
											</div>
											<pre
												class="p-3.5 bg-[#0f172a] dark:bg-black rounded-lg text-xs text-[#7dd3fc] overflow-x-auto leading-relaxed font-mono whitespace-pre-wrap break-all"
												>{{ curlCommand }}</pre
											>
										</div>
									</div>
								</el-collapse-item>
							</el-collapse>
						</div>
					</div>
				</div>
			</div>

			<!-- Skills 生成 Dialog -->
			<SkillsDialog v-model="skillsDialogVisible" :content="generatedSkills" />

			<!-- 新增参数 Dialog -->
			<el-dialog v-model="addParamDialogVisible" :title="t('apiSkillsUi.addParameter')" width="480px" :close-on-click-modal="false">
				<el-form :model="newParam" label-width="80px" class="px-2">
					<el-form-item :label="t('apiSkillsUi.parameterName')" required>
						<el-input v-model="newParam.key" :placeholder="t('apiSkillsUi.enterAParameterName')" />
					</el-form-item>
					<el-form-item :label="t('apiSkillsUi.type')" required>
						<el-select v-model="newParam.type" :placeholder="t('apiSkillsUi.selectAType')" style="width: 100%">
							<el-option label="string" value="string" />
							<el-option label="number" value="number" />
							<el-option label="integer" value="integer" />
							<el-option label="boolean" value="boolean" />
							<el-option label="array" value="array" />
							<el-option label="object" value="object" />
						</el-select>
					</el-form-item>
					<el-form-item :label="t('apiSkillsUi.required2')">
						<el-switch v-model="newParam.required" />
					</el-form-item>
					<el-form-item :label="t('apiSkillsUi.description')">
						<el-input v-model="newParam.description" type="textarea" :rows="3" :placeholder="t('apiSkillsUi.enterAParameterDescription')" />
					</el-form-item>
				</el-form>
				<template #footer>
					<el-button @click="addParamDialogVisible = false">{{ t('apiSkillsUi.cancel') }}</el-button>
					<el-button type="primary" @click="handleConfirmAddParam">{{ t('apiSkillsUi.confirm') }}</el-button>
				</template>
			</el-dialog>
		</div>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { ref, computed, onMounted, reactive, watch, nextTick, shallowRef } from 'vue';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { ArrowRight, Check, Plus, Delete, Close, Document } from '@element-plus/icons-vue';
import { useClipboard, useDebounceFn, useToggle, useLocalStorage, useAsyncState, useTimeoutFn, refDebounced } from '@vueuse/core';
import {
	fetchApiSkillServices,
	fetchApiSkillSchema,
	batchGetApiDescriptions,
	saveOrUpdateApiDescription,
	generateSkillsMarkdown,
} from '/@/api/knowledge/apiSkills';
import {
	parseEndpoints,
	generateExampleValue,
	extractRequestBodySchema,
	flattenParameters,
	type ApiEndpoint,
	type TagGroup,
	type FlatParameter,
} from './utils/openApiParser';
import type { EditedDescription } from './utils/skillGenerator';
import { generateCurl } from './utils/curlGenerator';
import SkillsDialog from './SkillsDialog.vue';
import {
	buildDescriptionMap,
	cloneEditableField,
	createSavedParamConfig,
	mergeSavedFields,
	parseSavedParamConfig,
	toStoredField,
	type EditableFlatParameter,
	type ParsedParamConfig,
} from './utils/paramConfig';

const { copy } = useClipboard();

// ========== 常量 ==========
const AUDIT_FIELD_NAMES = new Set([
	'id',
	'createTime',
	'create_time',
	'updateTime',
	'update_time',
	'createBy',
	'create_by',
	'updateBy',
	'update_by',
	'delFlag',
	'del_flag',
	'tenantId',
	'tenant_id',
]);

const METHOD_CLASS_MAP: Record<string, string> = {
	get: 'bg-blue-100 text-blue-700 dark:bg-blue-900/50 dark:text-blue-300',
	post: 'bg-blue-100 text-blue-700 dark:bg-blue-900 dark:text-blue-300',
	put: 'bg-blue-200 text-blue-800 dark:bg-blue-800/50 dark:text-blue-200',
	delete: 'bg-blue-300 text-blue-900 dark:bg-blue-700/50 dark:text-blue-100',
	patch: 'bg-blue-50 text-blue-600 dark:bg-blue-950/50 dark:text-blue-400',
};
const DEFAULT_METHOD_CLASS = 'bg-gray-100 text-gray-700';

interface TreeEndpoint extends ApiEndpoint {
	endpointKey: string;
	methodClass: string;
	searchText: string;
}

interface TreeGroup {
	tag: string;
	endpoints: TreeEndpoint[];
}

interface EditedDescriptionsResult {
	mergedGroups: TreeGroup[];
	nextCache: Map<string, EditedDescription>;
}

// ========== 环境配置 ==========
const isMicro = import.meta.env.VITE_IS_MICRO === 'true';
const curlBaseURL = import.meta.env.VITE_PROXY_DOMAIN_REAL || window.location.origin;

// ========== 服务选择（微服务模式） ==========
const {
	state: services,
	isLoading: servicesLoading,
	execute: loadServicesAsync,
} = useAsyncState(
	async () => {
		const res = await fetchApiSkillServices();
		return (res.data || []) as Array<{ id: string; name: string }>;
	},
	[],
	{ immediate: false }
);
const selectedService = useLocalStorage('swagger-curl:selected-service', '');

// ========== 接口数据 ==========
const apiGroups = ref<TreeGroup[]>([]);
const apisLoading = ref(false);
const openApiComponents = shallowRef<any>({});
const expandedTags = useLocalStorage<string[]>('swagger-curl:expanded-tags', [], {
	serializer: {
		read: (v: string) => JSON.parse(v),
		write: (v: string[]) => JSON.stringify(v),
	},
});
const searchKeyword = ref('');
const debouncedSearchKeyword = refDebounced(searchKeyword, 200);

const methodFilter = ref<string[]>(['get']);
function toggleMethodFilter(method: string) {
	const idx = methodFilter.value.indexOf(method);
	if (idx >= 0) {
		methodFilter.value.splice(idx, 1);
	} else {
		methodFilter.value.push(method);
	}
}

// ========== 多选接口 ==========
const selectedEndpoints = ref<TreeEndpoint[]>([]);
const selectedEndpoint = ref<TreeEndpoint | null>(null);
const swaggerApiSummaries = ref<Map<string, string>>(new Map());

// ========== 参数编辑 ==========
const flattenedParams = ref<EditableFlatParameter[]>([]);
const currentApiSummary = ref('');
const savingStatus = ref<'idle' | 'saving' | 'saved'>('idle');
const { start: startSavedTimer, stop: stopSavedTimer } = useTimeoutFn(
	() => {
		savingStatus.value = 'idle';
	},
	2000,
	{ immediate: false }
);

// ========== CURL 生成（原有功能） ==========
const pathParams = reactive<Record<string, string>>({});
const queryParams = reactive<Record<string, string>>({});
const bodyJson = ref('');

// ========== Skills Dialog ==========
const [skillsDialogVisible, toggleSkillsDialog] = useToggle(false);
const generatedSkills = ref('');
let serviceLoadToken = 0;
let pendingDescriptionHydration: Promise<void> | null = null;

// ========== 新增参数 Dialog ==========
const [addParamDialogVisible, toggleAddParamDialog] = useToggle(false);
const newParam = reactive({
	key: '',
	type: 'string',
	required: false,
	description: '',
});

// ========== 编辑数据缓存 ==========
const editedDescriptions = ref<Map<string, EditedDescription>>(new Map());
// 每个接口的 CURL 缓存（与 UI 预览保持一致）
const curlCache = ref<Map<string, string>>(new Map());

// ========== 计算属性 ==========
const expandedTagSet = computed(() => new Set(expandedTags.value));
const selectedEndpointKeySet = computed(() => new Set(selectedEndpoints.value.map((endpoint) => endpoint.endpointKey)));
const activeEndpointKey = computed(() => selectedEndpoint.value?.endpointKey || '');

// 已选接口显示（最多 5 个可见）
const visibleSelectedEndpoints = computed(() => selectedEndpoints.value.slice(0, 5));
const overflowSelectedEndpoints = computed(() => selectedEndpoints.value.slice(5));
const overflowCount = computed(() => Math.max(0, selectedEndpoints.value.length - 5));

const filteredGroups = computed(() => {
	const keyword = debouncedSearchKeyword.value.trim().toLowerCase();
	const methods = methodFilter.value;

	if (!keyword && methods.length === 0) {
		return apiGroups.value;
	}

	return apiGroups.value
		.map((group) => ({
			...group,
			endpoints: group.endpoints.filter((ep) => {
				const matchesKeyword = !keyword || ep.searchText.includes(keyword);
				const matchesMethod = methods.length === 0 || methods.includes(ep.method.toLowerCase());
				return matchesKeyword && matchesMethod;
			}),
		}))
		.filter((group) => group.endpoints.length > 0);
});

const pathParamFields = computed(() => selectedEndpoint.value?.parameters?.filter((p) => p.in === 'path') || []);
const queryParamFields = computed(() => selectedEndpoint.value?.parameters?.filter((p) => p.in === 'query') || []);
const showBody = computed(() => {
	if (!selectedEndpoint.value) return false;
	return ['post', 'put', 'patch', 'delete'].includes(selectedEndpoint.value.method);
});

const curlCommand = computed(() => {
	if (!selectedEndpoint.value) return '';
	return generateCurl(selectedEndpoint.value, curlBaseURL, pathParams, queryParams, bodyJson.value);
});

// ========== 辅助函数 ==========

function buildEndpointKey(method: string, path: string) {
	return `${method.toUpperCase()}:${path}`;
}

function createEndpointSearchText(endpoint: Pick<ApiEndpoint, 'method' | 'path' | 'summary'>) {
	return `${endpoint.path} ${endpoint.summary} ${endpoint.method}`.toLowerCase();
}

function createTreeEndpoint(endpoint: ApiEndpoint): TreeEndpoint {
	return {
		...endpoint,
		endpointKey: buildEndpointKey(endpoint.method, endpoint.path),
		methodClass: METHOD_CLASS_MAP[endpoint.method.toLowerCase()] || DEFAULT_METHOD_CLASS,
		searchText: createEndpointSearchText(endpoint),
	};
}

function createTreeGroups(groups: TagGroup[]): TreeGroup[] {
	return groups.map((group) => ({
		tag: group.tag,
		endpoints: group.endpoints.map((endpoint) => createTreeEndpoint(endpoint)),
	}));
}

function isSameEndpoint(a: Pick<ApiEndpoint, 'method' | 'path'>, b: Pick<ApiEndpoint, 'method' | 'path'>): boolean {
	return a.method === b.method && a.path === b.path;
}

function clearReactiveObject(obj: Record<string, any>) {
	Object.keys(obj).forEach((k) => delete obj[k]);
}

// ========== 方法 ==========

// 加载服务列表
async function loadServices() {
	try {
		await loadServicesAsync();
		if (services.value.length > 0) {
			selectedService.value = services.value[0].id;
			await handleServiceChange(selectedService.value);
		}
	} catch (error) {
		useMessage().error(t('apiSkillsUi.failedToLoadTheServiceList'));
	}
}

// 切换服务
async function handleServiceChange(serviceId: string) {
	apisLoading.value = true;
	const currentLoadToken = ++serviceLoadToken;

	try {
		const { data: openApiJson } = await fetchApiSkillSchema(serviceId);
		openApiComponents.value = openApiJson.components || {};
		const groups = createTreeGroups(parseEndpoints(openApiJson));

		swaggerApiSummaries.value = createSwaggerSummaryMap(groups);
		editedDescriptions.value = new Map();
		apiGroups.value = groups;
		expandedTags.value = [];
		selectedEndpoint.value = null;
		selectedEndpoints.value = [];
		flattenedParams.value = [];
		currentApiSummary.value = '';

		const hydrationPromise = hydrateEditedDescriptions(groups, serviceId, currentLoadToken);
		pendingDescriptionHydration = hydrationPromise;
	} catch (error) {
		useMessage().error(t('apiSkillsUi.failedToLoadTheApiDocument'));
	} finally {
		apisLoading.value = false;
	}
}

async function hydrateEditedDescriptions(groups: TreeGroup[], url: string, loadToken: number) {
	const { mergedGroups, nextCache } = await loadEditedDescriptions(groups);

	if (loadToken !== serviceLoadToken) {
		return;
	}

	editedDescriptions.value = nextCache;
	apiGroups.value = mergedGroups;

	if (pendingDescriptionHydration && loadToken === serviceLoadToken) {
		pendingDescriptionHydration = null;
	}
}

// 展开/折叠分组
function toggleTag(tag: string) {
	const index = expandedTags.value.indexOf(tag);

	if (index >= 0) {
		expandedTags.value.splice(index, 1);
	} else {
		expandedTags.value.push(tag);
	}
}

// 切换接口选择（多选）
function toggleEndpointSelection(ep: TreeEndpoint) {
	const index = selectedEndpoints.value.findIndex((e) => isSameEndpoint(e, ep));

	if (index >= 0) {
		selectedEndpoints.value.splice(index, 1);
	} else {
		if (selectedEndpoints.value.length >= 10) {
			useMessage().warning(t('apiSkillsUi.selectNoMoreThan10Endpoints'));
			return;
		}
		selectedEndpoints.value.push(ep);
	}

	// 同时设置为当前选中接口
	selectEndpoint(ep);
}

// 移除已选接口
function removeSelectedEndpoint(ep: TreeEndpoint) {
	const index = selectedEndpoints.value.findIndex((e) => isSameEndpoint(e, ep));
	if (index >= 0) {
		selectedEndpoints.value.splice(index, 1);
	}
}

// 清空全部已选
function clearAllSelected() {
	selectedEndpoints.value = [];
}

// 选中接口（用于右侧编辑）
function selectEndpoint(ep: TreeEndpoint) {
	selectedEndpoint.value = ep;
	const swaggerParams = buildSwaggerParams(ep);
	const editedData = editedDescriptions.value.get(buildEndpointKey(ep.method, ep.path));
	const savedConfig: ParsedParamConfig | undefined = editedData
		? {
				fields: editedData.paramFields,
				descriptionMap: editedData.paramDescriptions || {},
		  }
		: undefined;

	flattenedParams.value = mergeSavedFields(swaggerParams, savedConfig);
	currentApiSummary.value = editedData?.apiSummary || '';

	// 初始化 CURL 参数
	initCurlParams(ep);
}

// 过滤审计字段
function filterAuditFields(params: FlatParameter[]): FlatParameter[] {
	return params.filter((param) => {
		const displayName = getDisplayParamName(param.key);
		const parts = displayName.split('.');
		const lastName = parts[parts.length - 1];
		return !AUDIT_FIELD_NAMES.has(lastName);
	});
}

function createSwaggerSummaryMap(groups: TreeGroup[]) {
	const summaryMap = new Map<string, string>();

	groups.forEach((group) => {
		group.endpoints.forEach((endpoint) => {
			summaryMap.set(buildEndpointKey(endpoint.method, endpoint.path), endpoint.summary);
		});
	});

	return summaryMap;
}

function getOriginalApiSummary(endpoint: ApiEndpoint | null) {
	if (!endpoint) {
		return '';
	}

	return swaggerApiSummaries.value.get(buildEndpointKey(endpoint.method, endpoint.path)) || endpoint.summary;
}

function buildSwaggerParams(ep: ApiEndpoint): EditableFlatParameter[] {
	const allParams = flattenParameters(ep, openApiComponents.value);
	return filterAuditFields(allParams).map((param) => cloneEditableField(param));
}

function normalizeEditableFields(fields: EditableFlatParameter[]) {
	return fields.map((field) => ({
		...field,
		description: field.description || field.originalDescription || '',
	}));
}

function updateEndpointSummary(method: string, path: string, summary: string) {
	apiGroups.value.forEach((group) => {
		group.endpoints.forEach((endpoint) => {
			if (endpoint.method === method && endpoint.path === path) {
				endpoint.summary = summary;
				endpoint.searchText = createEndpointSearchText(endpoint);
			}
		});
	});

	selectedEndpoints.value.forEach((endpoint) => {
		if (endpoint.method === method && endpoint.path === path) {
			endpoint.summary = summary;
			endpoint.searchText = createEndpointSearchText(endpoint);
		}
	});

	if (selectedEndpoint.value?.method === method && selectedEndpoint.value.path === path) {
		selectedEndpoint.value.summary = summary;
		selectedEndpoint.value.searchText = createEndpointSearchText(selectedEndpoint.value);
	}
}

function updateEditedDescriptionCache(ep: ApiEndpoint, apiSummary: string | undefined, fields: EditableFlatParameter[]) {
	editedDescriptions.value.set(buildEndpointKey(ep.method, ep.path), {
		apiSummary,
		paramDescriptions: buildDescriptionMap(fields),
		paramFields: fields.map((field) => toStoredField(field)),
	});
}

async function loadEditedDescriptions(groups: TreeGroup[]): Promise<EditedDescriptionsResult> {
	const requests = groups.flatMap((group) =>
		group.endpoints.map((endpoint) => ({
			method: endpoint.method.toUpperCase(),
			path: endpoint.path,
		}))
	);

	if (requests.length === 0) {
		return {
			mergedGroups: groups,
			nextCache: new Map(),
		};
	}

	try {
		const res = await batchGetApiDescriptions(requests);
		const descriptions = res.data || {};
		const nextCache = new Map<string, EditedDescription>();

		const mergedGroups = groups.map((group) => ({
			...group,
			endpoints: group.endpoints.map((endpoint) => {
				const key = buildEndpointKey(endpoint.method, endpoint.path);
				const saved = descriptions[key];

				if (!saved) {
					return endpoint;
				}

				const parsedConfig = parseSavedParamConfig(saved.paramDescriptions);
				nextCache.set(key, {
					apiSummary: saved.apiSummary,
					paramDescriptions: parsedConfig.descriptionMap,
					paramFields: parsedConfig.fields,
				});

				return {
					...endpoint,
					summary: saved.apiSummary || endpoint.summary,
					searchText: createEndpointSearchText({
						method: endpoint.method,
						path: endpoint.path,
						summary: saved.apiSummary || endpoint.summary,
					}),
				};
			}),
		}));

		return {
			mergedGroups,
			nextCache,
		};
	} catch (error) {
		return {
			mergedGroups: groups,
			nextCache: new Map(),
		};
	}
}

// 接口描述变更（debounce 保存）
const handleApiSummaryChange = useDebounceFn(() => {
	saveDescription();
}, 500);

// 参数描述变更（debounce 保存）
const handleParamDescriptionChange = useDebounceFn(() => {
	saveDescription();
}, 500);

// 保存描述到后端
async function saveDescription() {
	if (!selectedEndpoint.value) return;

	savingStatus.value = 'saving';
	const normalizedFields = normalizeEditableFields(flattenedParams.value);

	// 构建请求数据
	const requestData = {
		method: selectedEndpoint.value.method.toUpperCase(),
		path: selectedEndpoint.value.path,
		apiSummary: currentApiSummary.value || undefined,
		paramDescriptions: JSON.stringify(createSavedParamConfig(normalizedFields)),
	};

	try {
		await saveOrUpdateApiDescription(requestData as any);

		// 更新缓存
		updateEditedDescriptionCache(selectedEndpoint.value, currentApiSummary.value || undefined, normalizedFields);
		updateEndpointSummary(
			selectedEndpoint.value.method,
			selectedEndpoint.value.path,
			currentApiSummary.value || getOriginalApiSummary(selectedEndpoint.value)
		);

		savingStatus.value = 'saved';
		stopSavedTimer();
		startSavedTimer();
	} catch (error) {
		useMessage().error(t('apiSkillsUi.failedToSave'));
		savingStatus.value = 'idle';
	}
}

// 为指定接口生成带示例值的 CURL 命令（纯函数，不操作全局状态）
function buildCurlForEndpoint(ep: ApiEndpoint): string {
	const components = openApiComponents.value;
	const epPathParams: Record<string, string> = {};
	const epQueryParams: Record<string, string> = {};

	ep.parameters
		?.filter((p) => p.in === 'path')
		.forEach((p) => {
			epPathParams[p.name] = generateExampleValue(p.schema, components, p.name, 0) || '';
		});
	ep.parameters
		?.filter((p) => p.in === 'query')
		.forEach((p) => {
			epQueryParams[p.name] = generateExampleValue(p.schema, components, p.name, 0) || '';
		});

	let epBodyJson = '';
	const bodySchema = extractRequestBodySchema(ep.requestBody);
	if (bodySchema && ['post', 'put', 'patch', 'delete'].includes(ep.method)) {
		const example = generateExampleValue(bodySchema, components, '', 0);
		if (example !== null) {
			epBodyJson = JSON.stringify(filterAuditFieldsFromObject(example), null, 2);
		}
	}

	return generateCurl(ep, curlBaseURL, epPathParams, epQueryParams, epBodyJson);
}

// 初始化 CURL 参数（操作全局响应式状态，供 UI 预览用）
function initCurlParams(ep: ApiEndpoint) {
	clearReactiveObject(pathParams);
	clearReactiveObject(queryParams);

	ep.parameters
		?.filter((p) => p.in === 'path')
		.forEach((p) => {
			pathParams[p.name] = generateExampleValue(p.schema, openApiComponents.value, p.name, 0) || '';
		});
	ep.parameters
		?.filter((p) => p.in === 'query')
		.forEach((p) => {
			queryParams[p.name] = generateExampleValue(p.schema, openApiComponents.value, p.name, 0) || '';
		});

	const bodySchema = extractRequestBodySchema(ep.requestBody);
	if (bodySchema && ['post', 'put', 'patch', 'delete'].includes(ep.method)) {
		const example = generateExampleValue(bodySchema, openApiComponents.value, '', 0);
		if (example !== null) {
			const filteredExample = filterAuditFieldsFromObject(example);
			bodyJson.value = JSON.stringify(filteredExample, null, 2);
		} else {
			bodyJson.value = '';
		}
	} else {
		bodyJson.value = '';
	}
}

// 从对象中过滤审计字段
function filterAuditFieldsFromObject(obj: any): any {
	if (obj === null || typeof obj !== 'object') {
		return obj;
	}

	if (Array.isArray(obj)) {
		return obj.map((item) => filterAuditFieldsFromObject(item));
	}

	const filtered: any = {};
	for (const [key, value] of Object.entries(obj)) {
		if (!AUDIT_FIELD_NAMES.has(key)) {
			filtered[key] = filterAuditFieldsFromObject(value);
		}
	}
	return filtered;
}

// 生成 Skills（调用后端接口，前端预处理 CURL 和参数）
async function handleGenerateSkills() {
	if (selectedEndpoints.value.length === 0) {
		useMessage().warning(t('apiSkillsUi.selectAnEndpointFirst'));
		return;
	}

	try {
		if (pendingDescriptionHydration) {
			perfLog('generate-skills:await-description-hydration', {
				selectedCount: selectedEndpoints.value.length,
			});
			await pendingDescriptionHydration;
		}

		const res = await generateSkillsMarkdown({
			endpoints: selectedEndpoints.value.map((ep) => {
				const key = buildEndpointKey(ep.method, ep.path);
				const editedData = editedDescriptions.value.get(key);

				// 合并编辑后的参数（与 selectEndpoint 逻辑一致）
				const swaggerParams = buildSwaggerParams(ep);
				const savedConfig: ParsedParamConfig | undefined = editedData
					? { fields: editedData.paramFields, descriptionMap: editedData.paramDescriptions || {} }
					: undefined;
				const mergedParams = mergeSavedFields(swaggerParams, savedConfig);

				return {
					method: ep.method,
					path: ep.path,
					summary: editedData?.apiSummary || ep.summary,
					curl: curlCache.value.get(key) || buildCurlForEndpoint(ep),
					params: mergedParams.map((p) => ({
						key: p.key,
						name: p.name,
						type: p.type,
						required: p.required,
						description: p.description,
					})),
				};
			}),
		});
		generatedSkills.value = res.data;
		toggleSkillsDialog(true);
	} catch (error) {
		useMessage().error(t('apiSkillsUi.failedToGenerateSkills'));
	}
}

// 复制 CURL
async function handleCopy() {
	await copy(curlCommand.value);
	useMessage().success(t('apiSkillsUi.copiedToClipboard'));
}

// 新增参数
function handleAddParam() {
	Object.assign(newParam, { key: '', type: 'string', required: false, description: '' });
	toggleAddParamDialog(true);
}

// 确认新增参数
function handleConfirmAddParam() {
	if (!newParam.key.trim()) {
		useMessage().warning(t('apiSkillsUi.enterAParameterName'));
		return;
	}

	// 检查参数名是否已存在
	if (flattenedParams.value.some((p) => p.key === newParam.key)) {
		useMessage().warning(t('apiSkillsUi.parameterNameAlreadyExists'));
		return;
	}

	// 添加到参数列表
	flattenedParams.value.push({
		key: newParam.key,
		name: newParam.key, // 添加 name 字段
		type: newParam.type,
		required: newParam.required,
		description: newParam.description,
		originalDescription: newParam.description,
	});

	// 关闭对话框
	toggleAddParamDialog(false);
	useMessage().success(t('apiSkillsUi.parameterAdded'));

	// 触发保存
	handleParamDescriptionChange();
}

// 删除参数
function handleDeleteParam(index: number) {
	const param = flattenedParams.value[index];

	// 使用 useMessageBox 确认删除
	useMessageBox()
		.confirm(t('apiSkillsUi.deleteParameterItsDescriptionWillBeLost', { name: getDisplayParamName(param.key) }), t('apiSkillsUi.confirmDeletion'), {
			get confirmButtonText() {
				return t('apiSkillsUi.confirm');
			},
			get cancelButtonText() {
				return t('apiSkillsUi.cancel');
			},
			type: 'warning',
		})
		.then(() => {
			flattenedParams.value.splice(index, 1);
			useMessage().success(t('apiSkillsUi.parameterDeleted'));

			// 触发保存
			handleParamDescriptionChange();
		})
		.catch(() => {
			// 用户取消删除
		});
}

// 获取显示用的参数名（去掉前缀）
function getDisplayParamName(key: string): string {
	// 去掉 query./path./body. 等前缀
	const parts = key.split('.');
	if (parts.length > 1 && ['query', 'path', 'body', 'header'].includes(parts[0])) {
		return parts.slice(1).join('.');
	}
	return key;
}

// 监听参数列表变化，同步更新 CURL 参数
watch(
	flattenedParams,
	(newParams) => {
		if (!selectedEndpoint.value) return;

		clearReactiveObject(pathParams);
		clearReactiveObject(queryParams);

		// 分类处理参数
		const bodyFields: Record<string, any> = {};
		let isBodyArray = false;
		const bodyArrayItems: any[] = [];

		newParams.forEach((param) => {
			const parts = param.key.split('.');
			const paramType = parts[0]; // query, path, body, header

			if (paramType === 'path') {
				const paramName = parts.slice(1).join('.');
				pathParams[paramName] = generateExampleValue({ type: param.type }, openApiComponents.value, paramName, 0) || '';
			} else if (paramType === 'query') {
				const paramName = parts.slice(1).join('.');
				queryParams[paramName] = generateExampleValue({ type: param.type }, openApiComponents.value, paramName, 0) || '';
			} else if (paramType === 'body') {
				// 检查是否是数组类型的 body
				if (param.key === 'body' && param.type.startsWith('array<')) {
					// body 本身就是数组
					isBodyArray = true;
					const itemType = param.type.match(/array<(.+)>/)?.[1] || 'string';
					bodyArrayItems.push(generateExampleValue({ type: itemType }, openApiComponents.value, 'item', 0));
				} else {
					// 处理 body[0].field 格式（数组元素的字段）
					const restPath = parts.slice(1).join('.');
					const arrayMatch = restPath.match(/^\[0\]\.(.+)$/);

					if (arrayMatch) {
						// body[0].field 格式 - 数组元素是对象
						isBodyArray = true;
						const fieldPath = arrayMatch[1].split('.');

						// 确保有数组项对象
						if (bodyArrayItems.length === 0) {
							bodyArrayItems.push({});
						}

						let current = bodyArrayItems[0];
						for (let i = 0; i < fieldPath.length - 1; i++) {
							if (!current[fieldPath[i]]) {
								current[fieldPath[i]] = {};
							}
							current = current[fieldPath[i]];
						}

						const lastKey = fieldPath[fieldPath.length - 1];
						current[lastKey] = generateExampleValue({ type: param.type }, openApiComponents.value, lastKey, 0);
					} else {
						// 普通对象字段
						const fieldPath = restPath.split('.');
						let current = bodyFields;

						for (let i = 0; i < fieldPath.length - 1; i++) {
							if (!current[fieldPath[i]]) {
								current[fieldPath[i]] = {};
							}
							current = current[fieldPath[i]];
						}

						const lastKey = fieldPath[fieldPath.length - 1];
						current[lastKey] = generateExampleValue({ type: param.type }, openApiComponents.value, lastKey, 0);
					}
				}
			}
		});

		// 更新 body JSON
		if (isBodyArray && bodyArrayItems.length > 0) {
			bodyJson.value = JSON.stringify(bodyArrayItems, null, 2);
		} else if (Object.keys(bodyFields).length > 0) {
			bodyJson.value = JSON.stringify(bodyFields, null, 2);
		} else if (!showBody.value) {
			bodyJson.value = '';
		}

		// 缓存当前接口的 CURL（nextTick 确保 curlCommand 已更新）
		nextTick(() => {
			if (selectedEndpoint.value) {
				curlCache.value.set(buildEndpointKey(selectedEndpoint.value.method, selectedEndpoint.value.path), curlCommand.value);
			}
		});
	},
	{ deep: true }
);

// 初始化
onMounted(() => {
	if (isMicro) {
		loadServices();
	} else {
		handleServiceChange('local');
	}
});
</script>
