import FcDesigner from '@form-create/designer';
import DataSelectorTable from './DataSelectorTable.vue';
import DataSelectorTablePreview from './DataSelectorTablePreview.vue';
import DataTableActionsEditor from './DataTableActionsEditor.vue';
import DataTableColumnsEditor from './DataTableColumnsEditor.vue';
import DataTableFetchConfig from './DataTableFetchConfig.vue';
import { DATA_TABLE_ACTIONS_EDITOR_NAME, DATA_TABLE_COLUMNS_EDITOR_NAME, DATA_TABLE_COMPONENT_NAME, DATA_TABLE_FETCH_CONFIG_NAME } from './types';

let registered = false;

export const registerDataSelectorTable = () => {
	if (registered) return;
	registered = true;

	FcDesigner.component(DATA_TABLE_COMPONENT_NAME, DataSelectorTable, DataSelectorTablePreview);
	FcDesigner.designerForm.component(DATA_TABLE_COLUMNS_EDITOR_NAME, DataTableColumnsEditor);
	FcDesigner.designerForm.component(DATA_TABLE_ACTIONS_EDITOR_NAME, DataTableActionsEditor);
	FcDesigner.designerForm.component(DATA_TABLE_FETCH_CONFIG_NAME, DataTableFetchConfig);
};
