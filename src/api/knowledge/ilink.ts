import request from '/@/utils/request';
import type { AxiosPromise } from 'axios';

export type ILinkBotLoginStatus = 'WAIT_SCAN' | 'LOGGED_IN' | 'EXPIRED' | 'DISABLED';
export type ILinkBindStatus = 'WAIT_SCAN' | 'WAIT_MESSAGE' | 'BOUND' | 'EXPIRED' | 'DISABLED';
export type ILinkFrontStatus = 'PENDING' | 'BOUND' | 'EXPIRED';

export interface ILinkBindSession {
	enabled: boolean;
	loggedIn?: boolean;
	ready: boolean;
	botId?: string;
	statusMessage?: string;
	qrCodeContent?: string;
	code?: string;
	scene?: string;
	botLoginStatus?: ILinkBotLoginStatus;
	bindStatus?: ILinkBindStatus;
	ilinkUserId?: string;
	userId?: number;
	username?: string;
	datasetId?: number;
	bindText?: string;
	bindQrContent?: string;
	expiresIn?: number;
	expireTime?: string;
	message?: string;
}

export interface ILinkBindSessionStatus {
	code?: string;
	scene?: string;
	waitingMessage?: boolean;
	botLoginStatus?: ILinkBotLoginStatus;
	bindStatus?: ILinkBindStatus;
	status: ILinkFrontStatus;
	bound: boolean;
	ilinkUserId?: string;
	botId?: string;
	tenantId?: number;
	userId?: number;
	username?: string;
	datasetId?: number;
	expireTime?: string;
	message?: string;
}

export function createIlinkBindSession(datasetId: string | number): AxiosPromise<ILinkBindSession> {
	return request({
		url: '/knowledge/ilink/bind-session',
		method: 'post',
		params: { datasetId },
	});
}

export function getIlinkCurrentBindStatus(datasetId: string | number): AxiosPromise<ILinkBindSessionStatus> {
	return request({
		url: '/knowledge/ilink/bind-session/current',
		method: 'get',
		params: { datasetId },
	});
}

export function getIlinkBindSessionStatus(scene: string): AxiosPromise<ILinkBindSessionStatus> {
	return request({
		url: `/knowledge/ilink/bind-session/${scene}`,
		method: 'get',
	});
}
