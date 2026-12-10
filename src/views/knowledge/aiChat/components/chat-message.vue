<template>
	<div class="flex flex-col py-3 rounded-lg group">
		<template v-if="(message.role as string) === 'assistant'">
			<!-- Assistant message -->
			<div
				class="relative chat chat-start message-assistant"
				v-if="
					message.content ||
					message.reasoning_content ||
					message.agentQuestions?.length ||
					message.toolInfoList ||
					message.agentInfo?.error ||
					ragTraceState
				"
			>
				<div class="chat-image avatar">
					<div class="flex items-center justify-center w-10 h-10 overflow-hidden rounded-full ring-offset-2">
						<div
							v-if="selectedKnowledge?.avatarUrl?.includes('svg')"
							v-html="selectedKnowledge?.avatarUrl"
							class="flex items-center justify-center w-full h-full svg-avatar"
						></div>
						<img
							v-else
							:src="selectedKnowledge?.avatarUrl?.includes('http') ? selectedKnowledge?.avatarUrl : baseURL + selectedKnowledge?.avatarUrl"
							class="object-cover w-full h-full"
						/>
					</div>
				</div>

				<div class="flex items-center gap-2 mb-1 chat-header">
					<span class="font-semibold text-base-content">{{ $t('aiChatUi.aiAssistant') }}</span>
					<time class="text-xs">{{ message.time }}</time>

					<!-- 操作按钮组 -->
					<div class="message-actions flex items-center gap-1">
						<button
							@click="handleCopyText(message.content)"
							class="btn btn-ghost btn-xs btn-circle tooltip"
							type="button"
							:aria-label="$t('aiChatUi.copy')"
							:data-tip="$t('aiChatUi.copy')"
							v-if="message.content"
						>
							<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
								<path
									stroke-linecap="round"
									stroke-linejoin="round"
									stroke-width="2"
									d="M8 16H6a2 2 0 01-2-2V6a2 2 0 012-2h8a2 2 0 012 2v2m-6 12h8a2 2 0 002-2v-8a2 2 0 00-2-2h-8a2 2 0 00-2 2v8a2 2 0 002 2z"
								/>
							</svg>
						</button>

						<audio-player
							ref="audioPlayerRef"
							:text="message.content"
							v-if="message === messageList[messageList.length - 1] && message.content && messageList.length > 1"
						/>

						<button
							@click="handleRegenerate()"
							class="btn btn-ghost btn-xs btn-circle tooltip"
							type="button"
							:aria-label="$t('aiChatUi.regenerate')"
							:data-tip="$t('aiChatUi.regenerate')"
							v-if="message === messageList[messageList.length - 1] && message.content && messageList.length > 1"
						>
							<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
								<path
									stroke-linecap="round"
									stroke-linejoin="round"
									stroke-width="2"
									d="M4 4v5h.582m15.356 2A8.001 8.001 0 004.582 9m0 0H9m11 11v-5h-.581m0 0a8.003 8.003 0 01-15.357-2m15.357 2H15"
								/>
							</svg>
						</button>

						<!-- 生成信息图按钮 -->
						<button
							@click="handleGenerateInfographic"
							class="btn btn-ghost btn-xs btn-circle tooltip"
							:data-tip="$t('aiChatUi.generateInfographic')"
							v-if="message === messageList[messageList.length - 1] && message.content && message.content.length > 200 && messageList.length > 1"
						>
							<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
								<path
									stroke-linecap="round"
									stroke-linejoin="round"
									stroke-width="2"
									d="M9 19v-6a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2a2 2 0 002-2zm0 0V9a2 2 0 012-2h2a2 2 0 012 2v10m-6 0a2 2 0 002 2h2a2 2 0 002-2m0 0V5a2 2 0 012-2h2a2 2 0 012 2v14a2 2 0 01-2 2h-2a2 2 0 01-2-2z"
								/>
							</svg>
						</button>

						<!-- 生成分析海报按钮 -->
						<button
							@click="handleGeneratePoster"
							class="btn btn-ghost btn-xs btn-circle tooltip"
							:data-tip="$t('aiChatUi.generateAnalysisPoster')"
							v-if="message === messageList[messageList.length - 1] && message.content && message.content.length > 200 && messageList.length > 1"
						>
							<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
								<path
									stroke-linecap="round"
									stroke-linejoin="round"
									stroke-width="2"
									d="M9 12h6m-6 4h6m2 5H7a2 2 0 01-2-2V5a2 2 0 012-2h5.586a1 1 0 01.707.293l5.414 5.414a1 1 0 01.293.707V19a2 2 0 01-2 2z"
								/>
							</svg>
						</button>

						<RagTraceButton v-if="ragTraceState" @open="emit('openRagTrace')" />

						<button
							v-if="reportSelectable"
							type="button"
							class="inline-flex h-7 min-h-7 items-center gap-1.5 whitespace-nowrap rounded-md border px-2 text-xs font-medium leading-none transition-colors duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary/40 focus-visible:ring-offset-2 dark:focus-visible:ring-offset-gray-900"
							:class="
								reportSelected
									? 'border-primary/30 bg-primary/10 text-primary hover:border-primary/40 hover:bg-primary/15 hover:text-primary dark:border-primary/40 dark:bg-primary/15 dark:text-primary'
									: 'border-transparent bg-transparent text-gray-500 hover:border-gray-200 hover:bg-gray-50 hover:text-gray-900 dark:text-gray-400 dark:hover:border-gray-700 dark:hover:bg-gray-800 dark:hover:text-gray-100'
							"
							:aria-pressed="reportSelected"
							:title="reportSelected ? $t('aiChatUi.removeFromReport') : $t('aiChatUi.addToReport')"
							@click="handleReportToggle"
						>
							<el-icon class="shrink-0 text-[15px]" aria-hidden="true">
								<DocumentChecked v-if="reportSelected" />
								<DocumentAdd v-else />
							</el-icon>
							{{ reportSelected ? $t('aiChatUi.added') : $t('aiChatUi.addToReport') }}
						</button>
					</div>
				</div>

				<!-- 消息内容卡片 -->
				<div class="chat-bubble text-base-content markdown-container" :class="{ 'ring-2 ring-primary/45': reportSelected }">
					<div class="flex flex-col gap-3">
						<!-- 深度思考折叠面板 -->
						<div v-if="message.reasoning_content" class="mb-1 border-b border-[var(--el-border-color-lighter)] pb-3">
							<button
								type="button"
								class="thinking-toggle inline-flex min-h-8 max-w-full cursor-pointer items-center gap-2 rounded border-0 bg-transparent p-0 text-sm font-medium leading-6 text-[var(--el-text-color-primary)] hover:text-primary"
								:aria-expanded="isThinkingExpanded"
								:aria-controls="thinkingPanelId"
								@click="collapseStates[thinkingPanelId] = !isThinkingExpanded"
							>
								<svg
									xmlns="http://www.w3.org/2000/svg"
									class="w-4 h-4 shrink-0 text-primary"
									fill="none"
									viewBox="0 0 24 24"
									stroke="currentColor"
									stroke-width="2"
								>
									<path
										stroke-linecap="round"
										stroke-linejoin="round"
										d="M9.663 17h4.673M12 3v1m6.364 1.636l-.707.707M21 12h-1M4 12H3m3.343-5.657l-.707-.707m2.828 9.9a5 5 0 117.072 0l-.548.547A3.374 3.374 0 0014 18.469V19a2 2 0 11-4 0v-.531c0-.895-.356-1.754-.988-2.386l-.548-.547z"
									/>
								</svg>
								<span>{{ $t('aiChatUi.reasoningCompletedIn') }}</span>
								<span class="whitespace-nowrap font-normal text-base-content/70 dark:text-gray-400">{{
									$t('aiChatUi.secondsCount', { count: message.thinking_time || '0' })
								}}</span>
								<el-icon class="thinking-chevron shrink-0 text-sm" :class="{ 'is-expanded': isThinkingExpanded }">
									<ArrowRight />
								</el-icon>
							</button>
							<div
								v-show="isThinkingExpanded"
								:id="thinkingPanelId"
								class="pt-3 text-sm leading-[1.75] whitespace-pre-wrap [overflow-wrap:anywhere] text-base-content/70 dark:text-gray-400"
							>
								{{ message.reasoning_content }}
							</div>
						</div>

						<!-- Agent 错误状态信息 -->

						<div v-if="message.agentInfo && message.agentInfo.error" class="mb-3">
							<div class="agent-error-panel">
								<div class="flex items-center gap-2">
									<svg
										xmlns="http://www.w3.org/2000/svg"
										class="flex-shrink-0 w-4 h-4 text-error"
										fill="none"
										viewBox="0 0 24 24"
										stroke="currentColor"
										stroke-width="2"
									>
										<path
											stroke-linecap="round"
											stroke-linejoin="round"
											d="M12 9v2m0 4h.01m-6.938 4h13.856c1.54 0 2.502-1.667 1.732-3L13.732 4c-.77-1.333-2.694-1.333-3.464 0L3.34 16c-.77 1.333.192 3 1.732 3z"
										/>
									</svg>
									<span class="text-xs text-error">{{ message.agentInfo.error }}</span>
								</div>
							</div>
						</div>

						<!-- 工具调用信息 -->
						<div v-if="!message.agentQuestions?.length && displayTools.length > 0" class="mb-3 space-y-2">
							<div
								v-for="(toolInfo, toolIndex) in displayTools"
								:key="`tool_${index}_${toolIndex}`"
								class="tool-call-panel"
								:class="{
									'collapse-open': collapseStates[`tool_${index}_${toolIndex}`] !== false,
								}"
							>
								<input
									type="checkbox"
									:checked="collapseStates[`tool_${index}_${toolIndex}`] === true"
									@change="collapseStates[`tool_${index}_${toolIndex}`] = !collapseStates[`tool_${index}_${toolIndex}`]"
									class="hidden"
								/>
								<div
									class="py-2 pr-10 cursor-pointer collapse-title"
									@click="collapseStates[`tool_${index}_${toolIndex}`] = !collapseStates[`tool_${index}_${toolIndex}`]"
								>
									<div class="flex items-center gap-2">
										<svg
											xmlns="http://www.w3.org/2000/svg"
											class="w-3.5 h-3.5 tool-icon flex-shrink-0"
											fill="none"
											viewBox="0 0 24 24"
											stroke="currentColor"
											stroke-width="2"
										>
											<path
												stroke-linecap="round"
												stroke-linejoin="round"
												d="M10.325 4.317c.426-1.756 2.924-1.756 3.35 0a1.724 1.724 0 002.573 1.066c1.543-.94 3.31.826 2.37 2.37a1.724 1.724 0 001.065 2.572c1.756.426 1.756 2.924 0 3.35a1.724 1.724 0 00-1.066 2.573c.94 1.543-.826 3.31-2.37 2.37a1.724 1.724 0 00-2.572 1.065c-.426 1.756-2.924 1.756-3.35 0a1.724 1.724 0 00-2.573-1.066c-1.543.94-3.31-.826-2.37-2.37a1.724 1.724 0 00-1.065-2.572c-1.756-.426-1.756-2.924 0-3.35a1.724 1.724 0 001.066-2.573c-.94-1.543.826-3.31 2.37-2.37.996.608 2.296.07 2.572-1.065z"
											/>
											<path stroke-linecap="round" stroke-linejoin="round" d="M15 12a3 3 0 11-6 0 3 3 0 016 0z" />
										</svg>
										<span class="tool-index-badge">{{ toolIndex + 1 }}</span>
										<span class="text-xs font-medium tool-name">{{
											toolInfo.name === 'MODEL_RETRY' ? $t('aiChatUi.agentProgress.MODEL_RETRYING') : toolInfo.name
										}}</span>
									</div>
								</div>
								<div class="collapse-content" v-show="collapseStates[`tool_${index}_${toolIndex}`] !== false">
									<div class="divider my-1.5 opacity-30"></div>
									<div v-if="toolData(toolInfo.params) !== undefined" class="px-3 pb-2">
										<h4 class="text-[11px] font-semibold mb-1.5 opacity-60">{{ $t('aiChatUi.callParameters') }}</h4>
										<div class="p-2 border rounded bg-base-100/50 border-base-200 dark:border-base-300/30">
											<pre class="whitespace-pre-wrap text-[11px] opacity-75 leading-relaxed">{{ getFormattedToolParams(toolInfo.params) }}</pre>
										</div>
									</div>
								</div>
							</div>
						</div>

						<!-- Fallback for single tool info (backward compatibility) -->
						<div
							v-else-if="
								!message.agentQuestions?.length && !message.toolInfoList?.length && message.toolInfo && visibleTools([message.toolInfo]).length
							"
							class="tool-call-panel"
							:class="{
								'collapse-open': collapseStates['tool_' + index] !== false,
							}"
						>
							<input
								type="checkbox"
								:checked="collapseStates['tool_' + index] !== false"
								@change="collapseStates['tool_' + index] = !collapseStates['tool_' + index]"
								class="hidden"
							/>
							<div class="py-2 pr-10 cursor-pointer collapse-title" @click="collapseStates['tool_' + index] = !collapseStates['tool_' + index]">
								<div class="flex items-center gap-2">
									<svg
										xmlns="http://www.w3.org/2000/svg"
										class="w-3.5 h-3.5 tool-icon flex-shrink-0"
										fill="none"
										viewBox="0 0 24 24"
										stroke="currentColor"
										stroke-width="2"
									>
										<path
											stroke-linecap="round"
											stroke-linejoin="round"
											d="M10.325 4.317c.426-1.756 2.924-1.756 3.35 0a1.724 1.724 0 002.573 1.066c1.543-.94 3.31.826 2.37 2.37a1.724 1.724 0 001.065 2.572c1.756.426 1.756 2.924 0 3.35a1.724 1.724 0 00-1.066 2.573c.94 1.543-.826 3.31-2.37 2.37a1.724 1.724 0 00-2.572 1.065c-.426 1.756-2.924 1.756-3.35 0a1.724 1.724 0 00-2.573-1.066c-1.543.94-3.31-.826-2.37-2.37a1.724 1.724 0 00-1.065-2.572c-1.756-.426-1.756-2.924 0-3.35a1.724 1.724 0 001.066-2.573c-.94-1.543.826-3.31 2.37-2.37.996.608 2.296.07 2.572-1.065z"
										/>
										<path stroke-linecap="round" stroke-linejoin="round" d="M15 12a3 3 0 11-6 0 3 3 0 016 0z" />
									</svg>
									<span class="tool-index-badge">1</span>
									<span class="text-xs font-medium tool-name">{{ message.toolInfo.name }}</span>
								</div>
							</div>
							<div class="collapse-content" v-show="collapseStates['tool_' + index] !== false">
								<div class="divider my-1.5 opacity-30"></div>
								<div v-if="toolData(message.toolInfo.params) !== undefined" class="px-3 pb-2">
									<h4 class="text-[11px] font-semibold mb-1.5 opacity-60">{{ $t('aiChatUi.callParameters') }}</h4>
									<div class="p-2 border rounded bg-base-100/50 border-base-200 dark:border-base-300/30">
										<pre class="whitespace-pre-wrap text-[11px] opacity-75 leading-relaxed">{{
											getFormattedToolParams(message.toolInfo.params)
										}}</pre>
									</div>
								</div>
							</div>
						</div>

						<!-- Tab 切换栏（仅在同时有 content 和 chartId 时显示） -->
						<div
							v-if="message.content && message.chartId && !message.infographicSyntax"
							class="flex items-center border-b border-gray-200 dark:border-gray-700 mb-3"
						>
							<button
								class="inline-flex items-center gap-1.5 px-4 py-2 text-[13px] font-medium border-b-2 -mb-px cursor-pointer transition-colors duration-200"
								:class="
									activeTab === 'analysis'
										? 'text-primary border-primary'
										: 'text-gray-500 dark:text-gray-400 border-transparent hover:text-gray-700 dark:hover:text-gray-300'
								"
								@click="activeTab = 'analysis'"
							>
								<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
									<path
										stroke-linecap="round"
										stroke-linejoin="round"
										d="M9 12h6m-6 4h6m2 5H7a2 2 0 01-2-2V5a2 2 0 012-2h5.586a1 1 0 01.707.293l5.414 5.414a1 1 0 01.293.707V19a2 2 0 01-2 2z"
									/></svg
								>{{ $t('aiChatUi.dataAnalysis') }}
							</button>
							<button
								class="inline-flex items-center gap-1.5 px-4 py-2 text-[13px] font-medium border-b-2 -mb-px cursor-pointer transition-colors duration-200"
								:class="
									activeTab === 'chart'
										? 'text-primary border-primary'
										: 'text-gray-500 dark:text-gray-400 border-transparent hover:text-gray-700 dark:hover:text-gray-300'
								"
								@click="activeTab = 'chart'"
							>
								<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
									<path
										stroke-linecap="round"
										stroke-linejoin="round"
										d="M9 19v-6a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2a2 2 0 002-2zm0 0V9a2 2 0 012-2h2a2 2 0 012 2v10m-6 0a2 2 0 002 2h2a2 2 0 002-2m0 0V5a2 2 0 012-2h2a2 2 0 012 2v14a2 2 0 01-2 2h-2a2 2 0 01-2-2z"
									/></svg
								>{{ $t('aiChatUi.chartVisualization') }}
							</button>
						</div>

						<!-- Main content -->
						<div
							ref="contentContainer"
							class="relative markdown-content"
							v-show="!message.chartId || activeTab === 'analysis'"
							v-if="!message.agentQuestions?.length && message.content && !message.infographicSyntax"
						>
							<MdRenderer
								v-if="selectedKnowledge?.id !== '-4'"
								:source="message.content"
								agent-files
								@file-download="handleAgentFileDownload"
								class="w-full"
							/>
							<MindMap v-else :text="message.content" :id="message.time || ''" />
							<router-link
								v-if="message.path"
								:to="message.path"
								class="absolute inline-flex items-center text-sm top-1 right-1 link link-primary shrink-0"
							>
								<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4 mr-1" fill="none" viewBox="0 0 24 24" stroke="currentColor">
									<path
										stroke-linecap="round"
										stroke-linejoin="round"
										stroke-width="2"
										d="M10 6H6a2 2 0 00-2 2v10a2 2 0 002 2h10a2 2 0 002-2v-4M14 4h6m0 0v6m0-6L10 14"
									/></svg
								>{{ $t('aiChatUi.openLink') }}</router-link
							>
						</div>

						<!-- Chart display for chartId messages -->
						<div v-if="message.chartId" v-show="activeTab === 'chart'" class="relative w-full overflow-hidden chart-container" style="height: 400px">
							<div class="p-3 h-full">
								<v-chart v-if="chartOption" class="w-full h-full" :option="chartOption" autoresize />

								<!-- 图表加载状态 -->
								<div v-else class="flex items-center justify-center h-full">
									<div class="flex flex-col items-center">
										<span class="mb-2 text-gray-500 dark:text-gray-400">{{ $t('aiChatUi.loadingChart') }}</span>
										<div class="flex space-x-2">
											<span class="text-gray-400 loading loading-spinner loading-md"></span>
										</div>
									</div>
								</div>
							</div>
						</div>
						<!-- Infographic display for infographicSyntax messages -->
						<div v-if="message.infographicSyntax" class="w-full">
							<infographic-renderer :syntax="message.infographicSyntax" :streaming="!isFinish && message === messageList[messageList.length - 1]" @edit="handleEditInfographic(message)" :show-actions="true" />
						</div>

						<div v-for="section in questionSections" :key="section.key" class="space-y-3">
							<details v-for="(tool, toolIndex) in visibleTools(section.tools)" :key="toolIndex" class="tool-call-panel" open>
								<summary class="cursor-pointer p-3 text-xs font-medium">{{ tool.name }}</summary>
								<pre class="whitespace-pre-wrap break-words p-3 text-xs opacity-75">{{ getFormattedToolParams(tool.params) }}</pre>
							</details>
							<MdRenderer
								v-if="section.content"
								:source="section.content"
								agent-files
								@file-download="handleAgentFileDownload"
								class="markdown-content w-full"
							/>
							<AgentQuestionCard
								v-if="section.question"
								:request="section.question"
								:active="!isFinish && message === messageList[messageList.length - 1]"
							/>
						</div>

						<!-- Confirm Form display for confirmForm messages -->
						<div v-if="message.confirmForm" class="w-full">
							<ChatConfirm :message="message" @confirm="handleConfirmForm" />
						</div>
					</div>
				</div>

				<!-- 参考资料 -->
				<div class="chat-footer" v-if="message.extLinks && message.extLinks.length > 0">
					<div class="references-section">
						<!-- 参考资料标题 -->
						<div class="flex items-center gap-1">
							<svg
								xmlns="http://www.w3.org/2000/svg"
								class="w-4 h-4 references-icon"
								fill="none"
								viewBox="0 0 24 24"
								stroke="currentColor"
								stroke-width="2"
							>
								<path
									stroke-linecap="round"
									stroke-linejoin="round"
									d="M9 12h6m-6 4h6m2 5H7a2 2 0 01-2-2V5a2 2 0 012-2h5.586a1 1 0 01.707.293l5.414 5.414a1 1 0 01.293.707V19a2 2 0 01-2 2z"
								/>
							</svg>
							<span class="text-xs font-medium references-title">{{ $t('aiChatUi.references') }}</span>
						</div>

						<!-- Badge 列表 -->
						<div class="flex flex-wrap gap-1.5">
							<div v-for="(link, linkIndex) in message.extLinks" :key="linkIndex" class="reference-badge">
								{{ link.name }}
							</div>
						</div>

						<!-- 相关度评分 -->
						<div v-if="message.extLinks[0].distance" class="flex items-center gap-2 ml-auto">
							<span class="text-xs references-label">{{
								$t('aiChatUi.relevanceScore', { score: Number(message.extLinks[0].distance).toPrecision(3) })
							}}</span>
						</div>
					</div>
				</div>

				<!-- 停止生成按钮 -->
				<div class="chat-footer" v-if="message === messageList[messageList.length - 1] && !isFinish">
					<button @click="handleStopGenerate()" class="btn-stop-generate-minimal">
						<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
							<circle cx="12" cy="12" r="9" stroke-linecap="round" stroke-linejoin="round" />
							<rect x="9" y="9" width="6" height="6" rx="1" stroke-linecap="round" stroke-linejoin="round" />
						</svg>
						<span>{{ $t('aiChatUi.stopGeneration') }}</span>
					</button>
				</div>
			</div>

			<!-- ===== 新增：相似问题区域 ===== -->
			<similar-questions
				v-if="shouldShowSimilarQuestions && message.role === 'assistant'"
				:questions="message.similarQuestions || []"
				:status="message.similarStatus || 'idle'"
				:is-finish="isFinish"
				@click-question="handleSimilarQuestionClick"
				class="ml-14"
			/>

			<!-- Loading indicator -->
			<div
				v-if="!isFinish && !message.content && !message.reasoning_content && !message.agentQuestions?.some((question) => question.status === 'asked')"
				class="flex items-center gap-2 justify-start ml-14"
				role="status"
			>
				<span class="loading loading-dots loading-md text-primary"></span>
				<span
					v-if="message === messageList[messageList.length - 1] && message.agentInfo?.phase && !displayTools.length && !message.agentInfo?.error"
					class="text-xs text-base-content/60"
				>
					{{ $t(`aiChatUi.agentProgress.${message.agentInfo.phase}`) }}
				</span>
			</div>
		</template>

		<template v-else-if="(message.role as string) === 'user'">
			<!-- User message -->
			<div class="chat chat-end message-user">
				<div class="chat-image avatar">
					<div class="flex items-center justify-center w-10 h-10 overflow-hidden rounded-full">
						<img
							alt="User avatar"
							:src="roleAlias[message.role]?.includes('http') ? roleAlias[message.role] : baseURL + roleAlias[message.role]"
							class="object-cover w-full h-full"
						/>
					</div>
				</div>

				<div class="flex items-center justify-end gap-2 mb-1 chat-header">
					<time class="text-xs">{{ message.time }}</time>
					<span class="font-semibold text-base-content">{{ userInfos.user.username }}</span>
				</div>

				<div class="chat-bubble text-base-content markdown-container">
					<div class="prose-sm prose markdown-content max-w-none" v-if="message.content">
						<MdRenderer :source="message.content || ''" />
					</div>
				</div>
			</div>
		</template>
	</div>

	<!-- Infographic Dialog (编辑/生成两种模式) -->
	<infographic-dialog
		v-if="showInfographicEditor"
		v-model="showInfographicEditor"
		mode="edit"
		:syntax="currentEditingMessage?.infographicSyntax || ''"
		@save="handleSaveInfographic"
	/>

	<infographic-dialog
		v-if="showInfographicDialog"
		v-model="showInfographicDialog"
		mode="generate"
		:source-message="message"
		:model-name="message.modelName"
	/>

	<!-- 分析海报对话框 -->
	<poster-dialog v-model="showPosterDialog" :source-message="message" :model-name="message.modelName" />
</template>

<script setup lang="ts">
import { toolData, visibleTools } from '../ts/toolDisplay';
import { i18n } from '/@/i18n';
import { useMessage } from '/@/hooks/message';

import { storeToRefs } from 'pinia';
import MdRenderer from '/@/components/MdRenderer/MdRenderer.vue';
import MindMap from '/@/components/MindMap/index.vue';
import AudioPlayer from './widgets/audio-player.vue';
import VChart from 'vue-echarts';
import ChatConfirm from './chat-confirm.vue';
import AgentQuestionCard from './AgentQuestionCard.vue';
import SimilarQuestions from './similar-questions.vue';
import PosterDialog from './poster-dialog.vue';
import { useIntervalFn } from '@vueuse/core';
import { ArrowRight, DocumentAdd, DocumentChecked } from '@element-plus/icons-vue';
import type { ChatMessage, SimilarQuestion } from '/@/types/knowledge/chat';
import type { RagTraceState } from '../ts/ragTrace';
import { useKnowledgeListener } from '../ts/useKnowledgeEvent';
import { useUserInfo } from '/@/stores/userInfo';
import { downloadAgentFile, getChartData } from '/@/api/knowledge/chat';
import { freezeReportChartOption, inferReportChartType, normalizeReportRecordId, reportRows } from '../ts/reportSelection';

import { use } from 'echarts/core';
import { BarChart, LineChart, PieChart } from 'echarts/charts';
import { GridComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import { parseTime } from '/@/utils/formatTime';
import RagTraceButton from './rag-trace/RagTraceButton.vue';

use([GridComponent, TooltipComponent, BarChart, LineChart, PieChart, CanvasRenderer]);

const InfographicRenderer = defineAsyncComponent(() => import('./infographic-renderer.vue'));
const InfographicDialog = defineAsyncComponent(() => import('./infographic-dialog.vue'));

const stores = useUserInfo();
const { userInfos } = storeToRefs(stores);

const downloadingAgentFile = ref(false);

const handleAgentFileDownload = async (path: string) => {
	if (downloadingAgentFile.value) return;
	downloadingAgentFile.value = true;
	try {
		const blob = await downloadAgentFile(path);
		// 全局异常处理可能以 HTTP 200 返回 JSON，不能将错误内容保存为文件。
		if (blob.type.includes('json')) {
			const error = JSON.parse(await blob.text());
			throw new Error(error.msg || i18n.global.t('aiChatUi.downloadFailed'));
		}
		const url = URL.createObjectURL(blob);
		const anchor = document.createElement('a');
		anchor.href = url;
		anchor.download = path.split('/').pop() || 'download';
		document.body.appendChild(anchor);
		anchor.click();
		anchor.remove();
		setTimeout(() => URL.revokeObjectURL(url), 1000);
	} catch (error) {
		useMessage().error(error instanceof Error ? error.message : i18n.global.t('aiChatUi.downloadFailed'));
	} finally {
		downloadingAgentFile.value = false;
	}
};

// 订阅 EventBus 获取完整 Dataset
const { selectedKnowledge } = useKnowledgeListener();

const props = defineProps({
	message: {
		type: Object as () => ChatMessage,
		required: true,
	},
	index: {
		type: Number,
		required: true,
	},
	messageList: {
		type: Array as () => ChatMessage[],
		required: true,
	},
	isFinish: {
		type: Boolean,
		default: true,
	},
	roleAlias: {
		type: Object,
		required: true,
	},
	collapseStates: {
		type: Object,
		required: true,
	},
	reportDataId: {
		type: String,
		default: '',
	},
	reportSelected: {
		type: Boolean,
		default: false,
	},
	ragTraceState: {
		type: Object as () => RagTraceState | undefined,
		default: undefined,
	},
});

const thinkingPanelId = computed(() => `thinking-content-${props.message.conversationId || ''}-${props.message.messageKey || props.index}`);
const isThinkingExpanded = computed(() => props.collapseStates[thinkingPanelId.value] !== false);

const emit = defineEmits(['copyText', 'regenerate', 'stopGenerate', 'addMessage', 'quickProblem', 'toggleReportSelection', 'openRagTrace']);
const chartOption = ref<Record<string, any> | null>(null);
const isPolling = ref(false); // 是否正在轮询中
const activeTab = ref<'analysis' | 'chart'>('analysis'); // Tab 切换状态
const pollAttempts = ref(0); // 轮询尝试次数计数器
const reportRecordId = computed(() => normalizeReportRecordId(props.message.messageKey));
const frozenReportRows = computed(() => reportRows(props.message.content || '', chartOption.value));
const reportSourceDataId = computed(() => {
	const messageIndex = props.messageList.indexOf(props.message);
	for (let index = messageIndex - 1; index >= 0; index -= 1) {
		const message = props.messageList[index];
		if (message?.role === 'user') return String(message.extDetails?.dataId || '');
	}
	return '';
});
const reportSelectable = computed(() => {
	const isCurrentStreamingMessage = props.message === props.messageList[props.messageList.length - 1] && !props.isFinish;
	return Boolean(
		props.reportDataId &&
			reportSourceDataId.value === props.reportDataId &&
			reportRecordId.value &&
			frozenReportRows.value.length > 0 &&
			!isCurrentStreamingMessage
	);
});

// 获取图表数据
const fetchChartData = async (chartId: string) => {
	try {
		const { data } = await getChartData(chartId);
		if (data) {
			const parsedOption = JSON.parse(data);

			// 应用现代化图表主题配置
			const enhancedOption = enhanceChartTheme(parsedOption);
			chartOption.value = enhancedOption;

			// 如果成功获取到有效数据，停止轮询
			if (chartOption.value) {
				isPolling.value = false;
				pause();
				activeTab.value = 'chart';
			}
		}
	} catch (error) {
		// 静默处理错误
	}

	// 限制最多轮询10次
	pollAttempts.value++;
	if (pollAttempts.value >= 10) {
		isPolling.value = false;
		pause(); // 达到最大轮询次数后停止
	}
};

// 增强图表主题配置
// 应用现代化的配色方案和样式
const enhanceChartTheme = (option: any) => {
	const isDark = document.documentElement.getAttribute('data-theme') === 'dark';

	// 现代化配色方案
	const modernColors = ['#2563EB', '#8B5CF6', '#10B981', '#F59E0B', '#EF4444', '#06B6D4', '#EC4899'];

	// 基础主题配置
	const baseTheme = {
		color: modernColors,
		backgroundColor: 'transparent',
		textStyle: {
			fontFamily: '-apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif',
			fontSize: 13,
			color: isDark ? '#D1D5DB' : '#374151',
		},
		grid: {
			left: '3%',
			right: '4%',
			bottom: '3%',
			top: '10%',
			containLabel: true,
		},
	};

	// 增强后的配置
	const enhanced = {
		...option,
		...baseTheme,
		color: option.color || modernColors,
		textStyle: {
			...baseTheme.textStyle,
			...option.textStyle,
		},
		grid: {
			...baseTheme.grid,
			...option.grid,
		},
	};

	// 如果有系列数据，应用现代化样式
	if (enhanced.series && Array.isArray(enhanced.series)) {
		enhanced.series = enhanced.series.map((series: any) => {
			if (series.type === 'line') {
				return {
					...series,
					smooth: true,
					symbolSize: 8,
					symbol: 'circle',
					lineStyle: {
						width: 3,
						...series.lineStyle,
					},
					itemStyle: {
						borderWidth: 2,
						...series.itemStyle,
					},
				};
			} else if (series.type === 'bar') {
				return {
					...series,
					barMaxWidth: 40,
					itemStyle: {
						borderRadius: [6, 6, 0, 0],
						...series.itemStyle,
					},
				};
			} else if (series.type === 'pie') {
				return {
					...series,
					radius: series.radius || ['40%', '70%'],
					itemStyle: {
						borderRadius: 8,
						borderColor: isDark ? '#1E293B' : '#fff',
						borderWidth: 2,
						...series.itemStyle,
					},
					label: {
						fontSize: 13,
						...series.label,
					},
				};
			}
			return series;
		});
	}

	// 增强坐标轴样式
	if (enhanced.xAxis) {
		const xAxisConfig = Array.isArray(enhanced.xAxis) ? enhanced.xAxis : [enhanced.xAxis];
		enhanced.xAxis = xAxisConfig.map((axis: any) => ({
			...axis,
			axisLine: {
				lineStyle: {
					color: isDark ? '#475569' : '#E5E7EB',
					...axis.axisLine?.lineStyle,
				},
				...axis.axisLine,
			},
			axisTick: {
				lineStyle: {
					color: isDark ? '#475569' : '#E5E7EB',
					...axis.axisTick?.lineStyle,
				},
				...axis.axisTick,
			},
			axisLabel: {
				color: isDark ? '#9CA3AF' : '#6B7280',
				fontSize: 12,
				...axis.axisLabel,
			},
		}));
	}

	if (enhanced.yAxis) {
		const yAxisConfig = Array.isArray(enhanced.yAxis) ? enhanced.yAxis : [enhanced.yAxis];
		enhanced.yAxis = yAxisConfig.map((axis: any) => ({
			...axis,
			axisLine: {
				lineStyle: {
					color: isDark ? '#475569' : '#E5E7EB',
					...axis.axisLine?.lineStyle,
				},
				...axis.axisLine,
			},
			axisTick: {
				lineStyle: {
					color: isDark ? '#475569' : '#E5E7EB',
					...axis.axisTick?.lineStyle,
				},
				...axis.axisTick,
			},
			axisLabel: {
				color: isDark ? '#9CA3AF' : '#6B7280',
				fontSize: 12,
				...axis.axisLabel,
			},
			splitLine: {
				lineStyle: {
					color: isDark ? '#334155' : '#F3F4F6',
					type: 'dashed',
					...axis.splitLine?.lineStyle,
				},
				...axis.splitLine,
			},
		}));
	}

	// 增强 tooltip 样式
	enhanced.tooltip = {
		trigger: 'axis',
		backgroundColor: isDark ? 'rgba(30, 41, 59, 0.95)' : 'rgba(255, 255, 255, 0.95)',
		borderColor: isDark ? '#475569' : '#E5E7EB',
		borderWidth: 1,
		textStyle: {
			color: isDark ? '#E5E7EB' : '#374151',
			fontSize: 13,
		},
		padding: [10, 15],
		extraCssText: 'border-radius: 8px; box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);',
		...enhanced.tooltip,
	};

	// 增强图例样式
	if (enhanced.legend) {
		enhanced.legend = {
			...enhanced.legend,
			textStyle: {
				color: isDark ? '#D1D5DB' : '#374151',
				fontSize: 13,
				...enhanced.legend.textStyle,
			},
			icon: 'circle',
			itemWidth: 10,
			itemHeight: 10,
			itemGap: 16,
		};
	}

	return enhanced;
};

// Setup interval to poll for chart data
// 设置轮询图表数据的定时器
const { pause, resume } = useIntervalFn(
	() => {
		if (props.message.chartId) {
			fetchChartData(props.message.chartId);
		}
	},
	2000, // Poll every 2 seconds 每2秒轮询一次
	{ immediate: false, immediateCallback: false }
);

// Watch for chartId changes to start/stop polling
// 监听chartId变化以开始/停止轮询
watch(
	() => props.message.chartId,
	(newChartId) => {
		if (newChartId && !isPolling.value) {
			isPolling.value = true;
			pollAttempts.value = 0; // 重置计数器
			// Fetch immediately and then start polling
			// 立即获取数据然后开始轮询
			fetchChartData(newChartId);
			resume();
		} else if (!newChartId && isPolling.value) {
			isPolling.value = false;
			pause(); // 当没有chartId时停止轮询
		}
	},
	{ immediate: true } // 立即执行
);

// Stop polling when component is unmounted
// 组件卸载时停止轮询
onUnmounted(() => {
	pause();
});

const handleCopyText = (content: string) => {
	emit('copyText', content);
};

const handleReportToggle = () => {
	if (!reportSelectable.value) return;
	emit('toggleReportSelection', {
		message: props.message,
		recordId: reportRecordId.value,
		rows: frozenReportRows.value,
		chartType: inferReportChartType(props.message.chartType, chartOption.value),
		chartOption: freezeReportChartOption(chartOption.value),
	});
};

const handleRegenerate = () => {
	emit('regenerate');
};

const handleStopGenerate = () => {
	// 停止生成的同时也停止轮询
	if (isPolling.value) {
		isPolling.value = false;
		pause();
	}
	emit('stopGenerate');
};

// 固定提问发生时的分界，续跑内容追加在该问题之后。
const questionSections = computed(() => {
	const questions = props.message.agentQuestions || [];
	if (!questions.length) return [];
	const content = props.message.content || '';
	const tools = props.message.toolInfoList || [];
	let contentStart = 0;
	let toolStart = 0;
	const sections = questions.map((question) => {
		const contentEnd = question.contentOffset ?? content.length;
		const toolEnd = question.toolOffset ?? tools.length;
		const section = {
			key: question.id,
			content: content.slice(contentStart, contentEnd),
			tools: tools.slice(toolStart, toolEnd),
			question: question as typeof question | undefined,
		};
		contentStart = contentEnd;
		toolStart = toolEnd;
		return section;
	});
	sections.push({ key: 'continuation', content: content.slice(contentStart), tools: tools.slice(toolStart), question: undefined });
	return sections;
});

const displayTools = computed(() => visibleTools(props.message.toolInfoList || []));

// 格式化工具参数，使 JSON 更易读
const getFormattedToolParams = (params: string): string => {
	try {
		const parsed = JSON.parse(params);
		return JSON.stringify(parsed, null, 2);
	} catch (error) {
		return params; // 如果不是有效的 JSON，则返回原始字符串
	}
};

// 处理确认表单
const handleConfirmForm = (result: any) => {
	// 提交成功后，向聊天窗口添加一条助手消息
	const assistantMessage = {
		role: 'assistant' as const,
		content: i18n.global.t('aiChatUi.formSubmittedYourRequestWasProcessedAndTheOperations') + result.message,
		time: parseTime(new Date()),
		path: result.path,
	} as ChatMessage;

	// 通过事件通知父组件添加消息
	emit('addMessage', assistantMessage);
};

// 编辑器相关状态
const showInfographicEditor = ref(false);
const currentEditingMessage = ref<ChatMessage | null>(null);

// 信息图生成Dialog状态
const showInfographicDialog = ref(false);

// 处理编辑信息图
const handleEditInfographic = (message: ChatMessage) => {
	currentEditingMessage.value = message;
	showInfographicEditor.value = true;
};

// 保存编辑后的信息图语法
const handleSaveInfographic = (newSyntax: string) => {
	if (currentEditingMessage.value) {
		currentEditingMessage.value.infographicSyntax = newSyntax;
	}
	showInfographicEditor.value = false;
};

// 生成信息图
const handleGenerateInfographic = () => {
	showInfographicDialog.value = true;
};

// 海报对话框状态
const showPosterDialog = ref(false);

// 生成分析海报
const handleGeneratePoster = () => {
	showPosterDialog.value = true;
};

// 是否显示相似问题（仅RAG和AI问数场景）
const shouldShowSimilarQuestions = computed(() => {
	// 排除特殊模式（-3文生图、-4脑图、-6业务联动、-8其他特殊功能、-9信息图）
	const excludedKnowledgeIds = ['-3', '-4', '-6', '-8', '-9'];
	return !excludedKnowledgeIds.includes(String(props.message.datasetId));
});

// 处理相似问题点击
const handleSimilarQuestionClick = (question: SimilarQuestion) => {
	// 触发新一轮对话，复用现有的快速提问事件
	emit('quickProblem', question);
};
</script>

<style scoped lang="scss">
@use './chat-message.scss' as *;
</style>
