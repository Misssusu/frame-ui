import fs from 'node:fs';
const dir = process.env.A2A_OUTPUT_DIR;
if (!dir || !process.env.A2A_ACCOUNTS_FILE) throw new Error('需要 A2A_OUTPUT_DIR 和 A2A_ACCOUNTS_FILE');
fs.mkdirSync(dir, { recursive: true });
const accounts = JSON.parse(fs.readFileSync(process.env.A2A_ACCOUNTS_FILE));
if (accounts.length !== 2 || new Set(accounts.map((a) => a.username)).size !== 2 || accounts.some((a) => !a.username || !a.token))
	throw new Error('需要两个不同用户名和有效 token');
const stamp = Date.now();
const observations = [];
let done = false;
const docker = async () => {
	const r = await fetch('http://127.0.0.1:2375/containers/json?all=true', { signal: AbortSignal.timeout(5000) });
	const list = await r.json();
	return list
		.filter((x) => x.Labels?.['pigx.a2a'] === 'true')
		.map((x) => ({
			id: x.Id,
			names: x.Names,
			state: x.State,
			status: x.Status,
			labels: x.Labels,
			mounts: x.Mounts?.map((m) => ({ name: m.Name, destination: m.Destination, rw: m.RW })),
			ports: x.Ports,
		}));
};
const poll = (async () => {
	while (!done) {
		try {
			observations.push({ at: Date.now(), containers: await docker() });
		} catch {}
		await new Promise((r) => setTimeout(r, 500));
	}
})();
const results = await Promise.all(
	accounts.map(async (a, i) => {
		const conversationId = 'a2a-e2e-' + stamp + '-' + i;
		const marker = 'A2A_USER_' + (i + 1) + '_' + stamp;
		const headers = { Authorization: 'Bearer ' + a.token, 'TENANT-ID': '1', 'Enc-Flag': 'false', 'Content-Type': 'application/json' };
		try {
			const r = await fetch('http://127.0.0.1:9999/admin/chat/create', {
				method: 'POST',
				signal: AbortSignal.timeout(15000),
				headers,
				body: JSON.stringify({
					datasetId: -12,
					conversationId,
					content: '请使用终端运行 sleep 10，然后只回复 ' + marker + '。不要读取或修改文件，不要访问外部网站。',
					extDetails: {},
				}),
			});
			const b = await r.json();
			if (b.code !== 0 || !b.data) throw Error('create HTTP ' + r.status + ' code ' + b.code + ' ' + b.msg);
			const started = Date.now();
			const response = await fetch('http://127.0.0.1:9999/admin/chat/msg/list?key=' + b.data, { headers, signal: AbortSignal.timeout(120000) });
			const body = await response.text();
			fs.writeFileSync(dir + '/stream-' + i + '.txt', body, { mode: 0o600 });
			const events = body
				.split('\n')
				.filter((l) => l.startsWith('data:'))
				.map((l) => JSON.parse(l.slice(5)));
			const answer = events.map((e) => (e.message === '[DONE]' ? '' : e.message || '')).join('');
			const terminal = events.find((e) => e.agentInfo && e.finish)?.agentInfo;
			return {
				username: a.username,
				conversationId,
				key: b.data,
				started,
				ended: Date.now(),
				http: response.status,
				marker,
				containsMarker: answer.trim() === marker,
				answer,
				terminal,
				body,
			};
		} catch (e) {
			return { username: a.username, conversationId, error: String(e) };
		}
	})
);
done = true;
await poll;
fs.writeFileSync(
	dir + '/concurrent-results.json',
	JSON.stringify({ version: process.env.A2A_VERSION_LABEL || 'unspecified', results, observations }, null, 2),
	{ mode: 0o600 }
);
for (const r of results) console.log(JSON.stringify({ ...r, body: undefined }));
console.log(
	'max simultaneous running containers',
	Math.max(0, ...observations.map((o) => o.containers.filter((c) => c.state === 'running' && !c.names.some((n) => n.endsWith('-upload') || n.endsWith('-init'))).length))
);

if (results.some((r) => r.error || !r.containsMarker || r.http !== 200 || r.terminal?.status !== '1' || r.terminal?.error != null))
	process.exitCode = 1;
