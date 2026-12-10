(function () {
	var containers = Array.from(document.querySelectorAll('.report-echart'));
	if (!containers.length) return;
	if (!window.echarts) {
		containers.forEach(function (container) {
			container.dataset.chartReady = 'error';
			container.textContent = '图表加载失败，请检查网络连接';
		});
		return;
	}
	var instances = containers.map(function (container) {
		try {
			var optionNode = document.getElementById(container.dataset.optionId);
			var option = JSON.parse(optionNode.textContent);
			var instance = window.echarts.init(container);
			instance.setOption(option);
			container.dataset.chartReady = 'true';
			return instance;
		} catch (error) {
			container.dataset.chartReady = 'error';
			container.textContent = '图表渲染失败';
			return null;
		}
	}).filter(Boolean);
	window.addEventListener('resize', function () {
		instances.forEach(function (instance) { instance.resize(); });
	});
})();
