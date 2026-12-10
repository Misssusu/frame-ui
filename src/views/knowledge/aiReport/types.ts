export interface ReportGenerateForm {
	reportId: string;
	model: string;
	prompt: string;
	polish: string;
}

export interface ReportDocumentData {
	html: string;
	type: 'html';
	timestamp: number;
}

export interface ReportDictOption {
	label: string;
	value: string;
}
