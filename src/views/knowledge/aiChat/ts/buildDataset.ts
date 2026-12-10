// src/views/knowledge/aiChat/ts/buildDataset.ts
import type { Dataset } from '/@/types/knowledge/chat';
import { defaultWelcomeMessage } from '/@/api/knowledge/chat';
import { getDetails } from '/@/api/knowledge/aiDataset';
import { getObj as getMcpObj } from '/@/api/knowledge/aiMcpConfig';
import { getObj as getDataObj } from '/@/api/knowledge/aiData';
import { getObj as getSkillObj } from '/@/api/knowledge/aiSkills';

/**
 * 特殊 ID 列表（从 defaultWelcomeMessage 获取）
 * 0: 自由模式, -7: 深度推理, -6: 业务联动, -2: Chat2BI, -8: MCP服务, -4: 文生脑图, -9: 信息图生成, -10: Skills
 */
const SPECIAL_IDS = ['0', '-7', '-6', '-2', '-8', '-4', '-9', '-10'];

/**
 * 增强参数接口
 */
export interface EnhancementParams {
	dataId?: string;
	mcpId?: string;
	flowId?: string;
	skillId?: string;
}

/**
 * 根据 ID 从 defaultWelcomeMessage 获取预定义 Dataset
 */
export function getDefaultDataset(id: string): Dataset | undefined {
	return defaultWelcomeMessage.find((item) => item.id === id);
}

/**
 * 判断是否为特殊 ID（使用预定义配置）
 */
export function isSpecialId(id: string): boolean {
	return SPECIAL_IDS.includes(id);
}

/**
 * 根据优先级获取 welcomeMsg（描述信息）
 * 优先级：mcpId > dataId > skillId > datasetId > 兜底配置
 *
 * @param enhancement 增强参数
 * @param baseWelcomeMsg 基础 welcomeMsg（来自 datasetId 或兜底配置）
 * @returns 最终的 welcomeMsg
 */
async function resolveWelcomeMsg(enhancement: EnhancementParams, baseWelcomeMsg?: string): Promise<string | undefined> {
	// 优先级 1：mcpId
	if (enhancement.mcpId) {
		try {
			const { data } = await getMcpObj(enhancement.mcpId);
			if (data?.description) {
				return data.description;
			}
		} catch {
			// Ignore detail lookup failures and fall back to lower-priority welcome text.
		}
	}

	// 优先级 2：dataId
	if (enhancement.dataId) {
		try {
			const { data } = await getDataObj(enhancement.dataId);
			if (data?.description) {
				return data.description;
			}
		} catch {
			// Ignore detail lookup failures and fall back to lower-priority welcome text.
		}
	}

	// 优先级 3：skillId
	if (enhancement.skillId) {
		const hasSingleSkillId = !enhancement.skillId.includes(',');
		if (!hasSingleSkillId) {
			return baseWelcomeMsg;
		}

		try {
			const { data } = await getSkillObj(enhancement.skillId);
			if (data?.description) {
				return data.description;
			}
		} catch {
			// Ignore detail lookup failures and fall back to lower-priority welcome text.
		}
	}

	// 优先级 4：使用基础 welcomeMsg（来自 datasetId 或兜底配置）
	return baseWelcomeMsg;
}

/**
 * 构建完整的 Dataset 对象
 *
 * @param datasetId 知识库 ID
 * @param enhancement 增强参数（mcpId, skillId, flowId, dataId）
 * @returns 完整的 Dataset 对象
 *
 * 逻辑：
 * 1. 特殊 ID：从 defaultWelcomeMessage 获取预定义配置
 * 2. 正常 ID：调用 API 获取知识库详情
 * 3. 按优先级获取 welcomeMsg：mcpId > dataId > skillId > datasetId > 兜底配置
 * 4. 头像来源：datasetId 或兜底配置（MCP/Data/Skill 无头像）
 * 5. 合并增强参数到最终 Dataset
 */
export async function buildCompleteDataset(datasetId: string, enhancement: EnhancementParams = {}): Promise<Dataset> {
	if (datasetId === '-11') datasetId = '0';
	let baseDataset: Dataset;

	// 特殊 ID：从预定义配置获取
	if (isSpecialId(datasetId)) {
		const preset = getDefaultDataset(datasetId);
		if (preset) {
			baseDataset = { ...preset };
		} else {
			// 兜底：使用自由模式
			baseDataset = { ...defaultWelcomeMessage[0], id: datasetId };
		}
	} else {
		// 正常知识库：调用 API 获取详情
		try {
			const { data } = await getDetails({ id: datasetId });
			baseDataset = data || { id: datasetId };
		} catch {
			// 失败时返回最小对象
			baseDataset = { id: datasetId };
		}
	}

	// 按优先级获取 welcomeMsg
	const welcomeMsg = await resolveWelcomeMsg(enhancement, baseDataset.welcomeMsg);

	// 合并增强参数，头像保持来自 baseDataset
	const result: Dataset = {
		...baseDataset,
		id: datasetId,
		welcomeMsg,
		dataId: enhancement.dataId || baseDataset.dataId || '',
		mcpId: enhancement.mcpId || baseDataset.mcpId || '',
		skillId: enhancement.skillId || baseDataset.skillId || '',
		flowId: enhancement.flowId || baseDataset.flowId || '',
	};
	// Preserve reactive preset labels after copying the dataset. Remote descriptions remain unchanged.
	const preset = isSpecialId(datasetId) ? getDefaultDataset(datasetId) : undefined;
	if (preset) {
		const fields: Array<'name' | 'description' | 'placeholder' | 'welcomeMsg'> = ['name', 'description', 'placeholder'];
		if (welcomeMsg === baseDataset.welcomeMsg) fields.push('welcomeMsg');
		for (const field of fields) {
			Object.defineProperty(result, field, {
				enumerable: true,
				configurable: true,
				get: () => preset[field],
				set(value: string | undefined) {
					Object.defineProperty(result, field, { value, writable: true, enumerable: true, configurable: true });
				},
			});
		}
	}
	return result;
}
