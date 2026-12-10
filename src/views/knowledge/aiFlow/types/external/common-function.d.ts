export interface CommonFunctions {
	copyText(content: string): Promise<void> | void;
}

export default function commonFunction(): CommonFunctions;
