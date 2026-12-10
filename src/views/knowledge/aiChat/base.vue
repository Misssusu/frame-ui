<template>
	<chat-index :datasetId="datasetId" />
</template>

<script setup lang="ts">
import ChatIndex from './index.vue';
import { useRoute } from 'vue-router';

const route = useRoute();
const datasetId = route.path.split('/').pop() ?? '';
</script>
