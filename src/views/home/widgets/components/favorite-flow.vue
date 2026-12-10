<script lang="ts">
import { dashboardWidgets } from '/@/utils/dashboardWidgets';

export default { ...dashboardWidgets['favorite-flow'] };
</script>
<template>
	<Shortcut :title="$t('home.quickNavigationFlowsTip')" :empty-description="$t('home.addFlowsRoutesTip')" type="flow"></Shortcut>
</template>

<script setup lang="ts" name="SysFavoriteDashboard">
import Shortcut from '/@/views/home/shortcut/index.vue';
</script>
