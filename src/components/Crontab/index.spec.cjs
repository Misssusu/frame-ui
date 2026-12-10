const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const test = require('node:test');

test('星期选项生成 Spring 六段表达式，周日为 0，回填后仍保持六段', () => {
	const source = fs.readFileSync(`${__dirname}/index.vue`, 'utf8');
	const script = source.split('<script>')[1].split('</script>')[0];
	const component = vm.runInNewContext(script.replace('export default', 'module.exports ='), { module: { exports: {} } });
	const emitted = [];
	const instance = { ...component.data(), modelValue: '0 0 2 ? * 0', $emit: (...args) => emitted.push(args) };
	for (const [name, method] of Object.entries(component.methods)) instance[name] = method.bind(instance);
	for (const [name, getter] of Object.entries(component.computed)) Object.defineProperty(instance, name, { get: getter.bind(instance) });
	instance.set();
	for (const [label, day] of [
		['周日', '0'],
		['周一', '1'],
		['周六', '6'],
	]) {
		instance.value.week.type = '3';
		instance.value.week.appoint = [instance.data.week.find((option) => option.label === label).value];
		instance.submit();
		assert.deepEqual(emitted.at(-1), ['update:modelValue', `0 0 2 ? * ${day}`]);
	}
	const sundayShortcut = require('./presets.mjs').cronPresets.find((preset) => preset.zh === '每周星期日零点').expression;
	instance.handleShortcuts(sundayShortcut);
	assert.deepEqual(emitted.at(-1), ['update:modelValue', '0 0 0 ? * 0']);
});
