/*
 * @Date: 2022-08-25 14:13:11
 * @LastEditors: StavinLi 495727881@qq.com
 * @LastEditTime: 2023-05-24 15:00:32
 * @FilePath: /Workflow-Vue3/src/store/index.js
 */
import { defineStore } from 'pinia';
import { FormConfigUserVO } from '/@/views/flow/form/const/types';
import { BpmModelFormType, type FormDesignData } from '/@/views/flow/form/const/constants';

const adminList: FormConfigUserVO[] = reactive([]);

export const useFlowStore = defineStore('flow', {
	state: () => {
		return {
			step1: {
				logo: '',
				name: '',
				flowId: '',
				groupId: undefined as string | undefined,
				adminList: adminList,
				remark: '',
			},
			step2: {
				formType: BpmModelFormType.NORMAL,
				formId: undefined,
				formCustomCreatePath: '',
				formCustomViewPath: '',
				formRule: [],
				formOption: {}
			} as FormDesignData,
			step3:{}
		};
	},
	actions: {
		setStep2(p: FormDesignData) {
			this.step2 = p;
		},
		clearStep1() {
			this.step1 = {
				logo: '',
				name: '',
				flowId: '',
				groupId: undefined as string | undefined,
				adminList: adminList,
				remark: '',
			};
		},
		clearStep2() {
			this.step2 = {
				formType: BpmModelFormType.NORMAL,
				formId: undefined,
				formCustomCreatePath: '',
				formCustomViewPath: '',
				formRule: []
			};
		},
		setStep3(p: any) {
			this.step3 = p;
		}
	},
});
