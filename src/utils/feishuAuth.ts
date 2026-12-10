import { StorageSerializers, useLocalStorage } from '@vueuse/core';
import { effectScope, type Ref } from 'vue';

const STATE_KEY = 'feishu-oauth-state';
const STATE_TTL = 5 * 60 * 1000;

interface FeishuAuthState {
	state: string;
	expiresAt: number;
}

// 每次操作读取最新存储，同步写入/删除后释放 watcher，避免跨窗口缓存与监听残留。
function withFeishuState<T>(action: (state: Ref<FeishuAuthState | null>) => T): T {
	const scope = effectScope();
	try {
		return scope.run(() =>
			action(
				useLocalStorage<FeishuAuthState | null>(STATE_KEY, null, {
					serializer: StorageSerializers.object,
					flush: 'sync',
					writeDefaults: false,
					listenToStorageChanges: false,
					onError: (error) => {
						throw error;
					},
				})
			)
		)!;
	} finally {
		scope.stop();
	}
}

/** 登录和绑定共用配置中的回调地址，确保与服务端换取 token 时一致。 */
export function createFeishuAuthUrl(app: { appId: string; redirectUrl?: string }, action: 'LOGIN' | 'BIND'): string {
	if (!app.appId || !app.redirectUrl) throw new Error('Missing Feishu configuration');
	const redirect = new URL(app.redirectUrl);
	if (redirect.origin !== window.location.origin || redirect.hash !== '#/authredirect' || redirect.search) {
		throw new Error('Invalid Feishu redirect URL');
	}
	const nonce = Array.from(crypto.getRandomValues(new Uint8Array(16)), (value) => value.toString(16).padStart(2, '0')).join('');
	const state = `FEISHU-${action}-${nonce}`;
	withFeishuState((storedState) => {
		storedState.value = { state, expiresAt: Date.now() + STATE_TTL };
	});
	const url = new URL('https://accounts.feishu.cn/open-apis/authen/v1/authorize');
	url.search = new URLSearchParams({ client_id: app.appId, response_type: 'code', redirect_uri: app.redirectUrl, state }).toString();
	return url.toString();
}

/** 弹窗与主窗口共享一次性 state；校验必须发生在登录或绑定请求之前。 */
export function consumeFeishuState(state: string): boolean {
	try {
		return withFeishuState((storedState) => {
			const pending = storedState.value;
			if (!pending || pending.state !== state || !Number.isFinite(pending.expiresAt) || pending.expiresAt <= Date.now()) return false;
			storedState.value = null;
			return true;
		});
	} catch {
		return false;
	}
}
