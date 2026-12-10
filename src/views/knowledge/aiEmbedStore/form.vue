<template>
	<el-dialog
		width="40%"
		:title="form.storeId ? t('knowledgeAiEmbedStore.edit') : t('knowledgeAiEmbedStore.add')"
		v-model="visible"
		:close-on-click-modal="false"
		draggable
	>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="90px" v-loading="loading">
			<el-row :gutter="24">
				<el-col :span="24" class="mb20">
					<el-form-item :label="t('knowledgeAiEmbedStore.type')" prop="storeType">
						<el-select v-model="form.storeType" :placeholder="t('knowledgeAiEmbedStore.selectAType')">
							<el-option :label="item.label" :value="item.value" v-for="(item, index) in supportedStoreTypes" :key="index"></el-option>
						</el-select>
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20">
					<el-form-item :label="t('knowledgeAiEmbedStore.name')" prop="name">
						<el-input v-model="form.name" :placeholder="t('knowledgeAiEmbedStore.enterAName')" />
					</el-form-item>
				</el-col>

				<el-col
					:span="24"
					class="mb20"
					v-if="form.storeType !== 'qdrant' && form.storeType !== 'redis' && form.storeType !== 'pgvector' && form.storeType !== 'neo4j'"
				>
					<el-form-item label="URI" prop="uri">
						<el-input v-model="form.uri" :placeholder="t('knowledgeAiEmbedStore.enterAUrl')" />
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.storeType === 'qdrant' || form.storeType === 'redis' || form.storeType === 'pgvector'">
					<el-form-item label="Host" prop="host">
						<el-input v-model="form.host" :placeholder="t('knowledgeAiEmbedStore.enterAHost')" />
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.storeType === 'qdrant' || form.storeType === 'redis' || form.storeType === 'pgvector'">
					<el-form-item :label="t('knowledgeAiEmbedStore.port')" prop="port">
						<el-input-number v-model="form.port" :placeholder="t('knowledgeAiEmbedStore.enterAPort')" />
					</el-form-item>
				</el-col>

				<!-- Neo4j URI 配置 -->
				<el-col :span="24" class="mb20" v-if="form.storeType === 'neo4j'">
					<el-form-item label="URI" prop="uri">
						<el-input v-model="form.uri" :placeholder="t('knowledgeAiEmbedStore.enterAUri')" />
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.storeType !== 'pgvector' && form.storeType !== 'neo4j'">
					<el-form-item :label="t('knowledgeAiEmbedStore.key')" prop="apiKey">
						<el-input v-model="form.apiKey" :placeholder="t('knowledgeAiEmbedStore.enterAKey')" />
					</el-form-item>
				</el-col>

				<el-col :span="24" class="mb20" v-if="form.storeType === 'milvus'">
					<el-form-item :label="t('knowledgeAiEmbedStore.database')" prop="extData">
						<el-input v-model="form.extData" :placeholder="t('knowledgeAiEmbedStore.enterADatabase')" />
					</el-form-item>
				</el-col>

				<!-- PgVector 特有配置 -->
				<template v-if="form.storeType === 'pgvector'">
					<el-col :span="24" class="mb20">
						<el-form-item :label="t('knowledgeAiEmbedStore.username')" prop="pgUsername">
							<el-input v-model="form.pgUsername" :placeholder="t('knowledgeAiEmbedStore.enterAUsername')" />
						</el-form-item>
					</el-col>

					<el-col :span="24" class="mb20">
						<el-form-item :label="t('knowledgeAiEmbedStore.password')" prop="pgPassword">
							<el-input v-model="form.pgPassword" type="password" :placeholder="t('knowledgeAiEmbedStore.enterAPassword')" show-password />
						</el-form-item>
					</el-col>

					<el-col :span="24" class="mb20">
						<el-form-item :label="t('knowledgeAiEmbedStore.database')" prop="pgDatabase">
							<el-input v-model="form.pgDatabase" :placeholder="t('knowledgeAiEmbedStore.enterADatabaseName')" />
						</el-form-item>
					</el-col>

					<el-col :span="24" class="mb20">
						<el-form-item :label="t('knowledgeAiEmbedStore.dimensions')" prop="pgDimension">
							<el-input-number v-model="form.pgDimension" :min="1" :max="4096" :placeholder="t('knowledgeAiEmbedStore.enterVectorDimensions')" />
						</el-form-item>
					</el-col>
				</template>

				<!-- Neo4j 特有配置 -->
				<template v-if="form.storeType === 'neo4j'">
					<el-col :span="24" class="mb20">
						<el-form-item :label="t('knowledgeAiEmbedStore.username')" prop="neo4jUsername">
							<el-input v-model="form.neo4jUsername" :placeholder="t('knowledgeAiEmbedStore.enterAUsername')" />
						</el-form-item>
					</el-col>

					<el-col :span="24" class="mb20">
						<el-form-item :label="t('knowledgeAiEmbedStore.password')" prop="neo4jPassword">
							<el-input v-model="form.neo4jPassword" type="password" :placeholder="t('knowledgeAiEmbedStore.enterAPassword')" show-password />
						</el-form-item>
					</el-col>

					<el-col :span="24" class="mb20">
						<el-form-item :label="t('knowledgeAiEmbedStore.database')" prop="neo4jDatabase">
							<el-input v-model="form.neo4jDatabase" :placeholder="t('knowledgeAiEmbedStore.enterADatabaseName')" />
						</el-form-item>
					</el-col>

					<el-col :span="24" class="mb20">
						<el-form-item :label="t('knowledgeAiEmbedStore.dimensions')" prop="neo4jDimension">
							<el-input-number v-model="form.neo4jDimension" :min="1" :max="4096" :placeholder="t('knowledgeAiEmbedStore.enterVectorDimensions')" />
						</el-form-item>
					</el-col>
				</template>

				<el-col :span="24" class="mb20">
					<el-form-item prop="useTls" v-if="form.storeType === 'qdrant'">
						<template #label> TLS<tip :content="t('knowledgeAiEmbedStore.httpsAuthentication')" /> </template>
						<el-radio-group v-model="form.useTls">
							<el-radio :key="index" :value="item.value" border v-for="(item, index) in yes_no_type">{{ item.label }} </el-radio>
						</el-radio-group>
					</el-form-item>
				</el-col>
			</el-row>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false"> {{ t('knowledgeAiEmbedStore.cancel') }} </el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading"> {{ t('knowledgeAiEmbedStore.confirm') }} </el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiEmbedStoreDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj, validateExist } from '/@/api/knowledge/aiEmbedStore';
import { isMaskedValue } from '/@/utils/validate';
const emit = defineEmits(['refresh']);

// 定义变量内容
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);
// 定义字典
const { embed_store_type, yes_no_type } = useDict('embed_store_type', 'yes_no_type');
const supportedStoreTypes = computed(() => embed_store_type.value.filter((item) => item.value !== 'seekdb'));

// 提交表单数据
const form = reactive({
	storeId: '',
	name: '',
	storeType: 'milvus',
	host: '127.0.0.1',
	port: 6334,
	uri: 'http://127.0.0.1:19530',
	apiKey: '',
	extData: 'default',
	useTls: '0',
	// PgVector 特有字段
	pgUsername: 'postgres',
	pgPassword: 'postgres',
	pgDatabase: 'database',
	pgDimension: 4096,
	// Neo4j 特有字段
	neo4jUsername: 'neo4j',
	neo4jPassword: 'neo4jneo4j',
	neo4jDatabase: 'neo4j',
	neo4jDimension: 4096,
});

// 监听 storeType 变化，设置默认端口和URI（仅在新建模式下）
watch(
	() => form.storeType,
	(newType) => {
		// 只在新建模式下设置默认值，编辑模式下不覆盖已有数据
		if (form.storeId) return;

		if (newType === 'pgvector') {
			form.port = 5432;
		} else if (newType === 'qdrant') {
			form.port = 6334;
		} else if (newType === 'redis') {
			form.port = 6379;
		} else if (newType === 'neo4j') {
			form.uri = 'neo4j://localhost:7687';
		}
	}
);

// 定义校验规则
const dataRules = computed(() => ({
	name: [
		{ required: true, message: t('knowledgeAiEmbedStore.aNameIsRequired'), trigger: 'blur' },
		{ max: 64, message: t('knowledgeAiEmbedStore.cannotExceed64Characters'), trigger: 'blur' },
		{
			validator: (rule: any, value: any, callback: any) => {
				validateExist(rule, value, callback, form.storeId !== '');
			},
			trigger: 'blur',
		},
	],
	storeType: [{ required: true, message: t('knowledgeAiEmbedStore.aTypeIsRequired'), trigger: 'blur' }],
	host: [
		{ required: true, message: t('knowledgeAiEmbedStore.aHostIsRequired'), trigger: 'blur' },
		{ max: 255, message: t('knowledgeAiEmbedStore.cannotExceed255Characters'), trigger: 'blur' },
	],
	port: [
		{ required: true, message: t('knowledgeAiEmbedStore.aPortIsRequired'), trigger: 'blur' },
		{ type: 'number', max: 65535, message: t('knowledgeAiEmbedStore.thePortCannotExceed65535'), trigger: 'blur' },
	],
	uri: [
		{ required: true, message: t('knowledgeAiEmbedStore.anAddressIsRequired'), trigger: 'blur' },
		{ max: 255, message: t('knowledgeAiEmbedStore.cannotExceed255Characters'), trigger: 'blur' },
		{
			validator: (rule: any, value: any, callback: any) => {
				// URI变化时，重新验证数据库字段
				nextTick(() => {
					if (dataFormRef.value) {
						dataFormRef.value.validateField('extData');
					}
				});
				callback();
			},
			trigger: 'blur',
		},
	],
	extData: [
		{ max: 255, message: t('knowledgeAiEmbedStore.cannotExceed255Characters'), trigger: 'blur' },
		{
			validator: (rule: any, value: any, callback: any) => {
				// 检查URI是否包含.zilliz.com.cn（在线服务）
				if (form.uri && form.uri.includes('.zilliz.com.cn')) {
					if (!value) {
						callback(new Error(t('knowledgeAiEmbedStore.aDatabaseIsRequiredWhenUsingTheZillizOnlineService')));
						return;
					}
					// 检查数据库字段格式是否为 db_xxxx
					const dbPattern = /^db_\w+$/;
					if (!dbPattern.test(value)) {
						callback(new Error(t('knowledgeAiEmbedStore.theDatabaseMustUseTheDbIdFormatForTheZillizOnline')));
						return;
					}
				}
				callback();
			},
			trigger: 'blur',
		},
	],
	// PgVector 校验规则
	pgUsername: [
		{ required: true, message: t('knowledgeAiEmbedStore.aUsernameIsRequired'), trigger: 'blur' },
		{ max: 64, message: t('knowledgeAiEmbedStore.cannotExceed64Characters'), trigger: 'blur' },
	],
	pgPassword: [
		{ required: true, message: t('knowledgeAiEmbedStore.aPasswordIsRequired'), trigger: 'blur' },
		{ max: 255, message: t('knowledgeAiEmbedStore.cannotExceed255Characters'), trigger: 'blur' },
	],
	pgDatabase: [
		{ required: true, message: t('knowledgeAiEmbedStore.aDatabaseNameIsRequired'), trigger: 'blur' },
		{ max: 64, message: t('knowledgeAiEmbedStore.cannotExceed64Characters'), trigger: 'blur' },
	],
	pgDimension: [
		{ required: true, message: t('knowledgeAiEmbedStore.dimensionsAreRequired'), trigger: 'blur' },
		{ type: 'number', min: 1, max: 4096, message: t('knowledgeAiEmbedStore.dimensionsMustBeBetween1And4096'), trigger: 'blur' },
	],
	// Neo4j 校验规则
	neo4jUsername: [
		{ required: true, message: t('knowledgeAiEmbedStore.aUsernameIsRequired'), trigger: 'blur' },
		{ max: 64, message: t('knowledgeAiEmbedStore.cannotExceed64Characters'), trigger: 'blur' },
	],
	neo4jPassword: [
		{ required: true, message: t('knowledgeAiEmbedStore.aPasswordIsRequired'), trigger: 'blur' },
		{ max: 255, message: t('knowledgeAiEmbedStore.cannotExceed255Characters'), trigger: 'blur' },
	],
	neo4jDatabase: [
		{ required: true, message: t('knowledgeAiEmbedStore.aDatabaseNameIsRequired'), trigger: 'blur' },
		{ max: 64, message: t('knowledgeAiEmbedStore.cannotExceed64Characters'), trigger: 'blur' },
	],
	neo4jDimension: [
		{ required: true, message: t('knowledgeAiEmbedStore.dimensionsAreRequired'), trigger: 'blur' },
		{ type: 'number', min: 1, max: 4096, message: t('knowledgeAiEmbedStore.dimensionsMustBeBetween1And4096'), trigger: 'blur' },
	],
}));

// 打开弹窗
const openDialog = (id: string) => {
	visible.value = true;
	form.storeId = '';
	form.extData = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// 获取aiEmbedStore信息
	if (id) {
		form.storeId = id;
		getaiEmbedStoreData(id);
	}
};

// 提交
const onSubmit = async () => {
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) return false;

	try {
		loading.value = true;
		// 修复TypeScript错误：正确处理apiKey的类型
		const submitForm = { ...form };

		// 处理 pgvector 类型的特殊逻辑
		if (form.storeType === 'pgvector') {
			// 将 pgvector 的配置信息存储到 extData 中
			// 如果密码是脱敏值，则不包含在配置中，避免提交错误数据
			const pgConfig: Record<string, any> = {
				username: form.pgUsername,
				database: form.pgDatabase,
				dimension: form.pgDimension,
			};
			if (!isMaskedValue(form.pgPassword)) {
				pgConfig.password = form.pgPassword;
			}
			submitForm.extData = JSON.stringify(pgConfig);

			// 清空不需要的字段
			submitForm.apiKey = '';
		} else if (form.storeType === 'neo4j') {
			// 将 neo4j 的配置信息存储到 extData 中
			// 如果密码是脱敏值，则不包含在配置中，避免提交错误数据
			const neo4jConfig: Record<string, any> = {
				username: form.neo4jUsername,
				database: form.neo4jDatabase,
				dimension: form.neo4jDimension,
			};
			if (!isMaskedValue(form.neo4jPassword)) {
				neo4jConfig.password = form.neo4jPassword;
			}
			submitForm.extData = JSON.stringify(neo4jConfig);

			// 清空不需要的字段
			submitForm.apiKey = '';
		} else {
			// 清除脱敏占位符，避免提交错误的数据
			if (isMaskedValue(submitForm.apiKey)) {
				submitForm.apiKey = '';
			}
		}

		// 移除 pgvector 和 neo4j 特有的临时字段
		delete (submitForm as any).pgUsername;
		delete (submitForm as any).pgPassword;
		delete (submitForm as any).pgDatabase;
		delete (submitForm as any).pgDimension;
		delete (submitForm as any).neo4jUsername;
		delete (submitForm as any).neo4jPassword;
		delete (submitForm as any).neo4jDatabase;
		delete (submitForm as any).neo4jDimension;

		form.storeId ? await putObj(submitForm) : await addObj(submitForm);
		useMessage().success(form.storeId ? t('knowledgeAiEmbedStore.changesSaved') : t('knowledgeAiEmbedStore.added'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err.msg);
	} finally {
		loading.value = false;
	}
};

// 初始化表单数据
const getaiEmbedStoreData = (id: string) => {
	// 获取数据
	loading.value = true;
	getObj({ storeId: id })
		.then((res: any) => {
			Object.assign(form, res.data);

			// 如果是 pgvector 类型，解析 extData 中的配置
			if (form.storeType === 'pgvector' && form.extData) {
				try {
					const pgConfig = JSON.parse(form.extData);
					form.pgUsername = pgConfig.username || 'postgres';
					form.pgPassword = pgConfig.password || 'postgres';
					form.pgDatabase = pgConfig.database || 'database';
					form.pgDimension = pgConfig.dimension || 4096;
				} catch (e) {
					// 解析失败时使用默认值
					form.pgUsername = 'postgres';
					form.pgPassword = 'postgres';
					form.pgDatabase = 'database';
					form.pgDimension = 4096;
				}
			}

			// 如果是 neo4j 类型，解析 extData 中的配置
			if (form.storeType === 'neo4j' && form.extData) {
				try {
					const neo4jConfig = JSON.parse(form.extData);
					form.neo4jUsername = neo4jConfig.username || 'neo4j';
					form.neo4jPassword = neo4jConfig.password || 'neo4j';
					form.neo4jDatabase = neo4jConfig.database || 'neo4j';
					form.neo4jDimension = neo4jConfig.dimension || 4096;
				} catch (e) {
					// 解析失败时使用默认值
					form.neo4jUsername = 'neo4j';
					form.neo4jPassword = 'neo4j';
					form.neo4jDatabase = 'neo4j';
					form.neo4jDimension = 4096;
				}
			}
		})
		.finally(() => {
			loading.value = false;
		});
};

// 暴露变量
defineExpose({
	openDialog,
});
</script>
