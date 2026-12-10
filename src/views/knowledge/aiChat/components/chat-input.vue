<template>
	<!-- 聊天输入框容器，固定在底部 -->
	<div class="sticky w-full px-2 bottom-4">
		<!-- 主要输入区域容器 -->
		<div class="flex items-center justify-center w-full px-4 py-3">
			<label for="prompt" class="sr-only">Enter your prompt</label>

			<!-- 统一的卡片容器 - 优化版 -->
			<div
				class="w-full overflow-visible transition-all duration-200 border shadow-lg md:w-4/5 bg-base-100 dark:bg-base-200/70 backdrop-blur-md border-base-300/50 dark:border-base-300/30 rounded-2xl dark:shadow-xl hover:shadow-xl dark:hover:shadow-2xl focus-within:border-primary/50 dark:focus-within:border-primary/40 focus-within:shadow-primary/20 dark:focus-within:shadow-primary/10 focus-within:ring-2 focus-within:ring-primary/10 dark:focus-within:ring-primary/20"
			>
				<div
					v-if="props.voiceStatusText"
					class="overflow-hidden rounded-t-2xl pb-px bg-gradient-to-r from-red-50/95 to-orange-50/95 dark:from-red-900/25 dark:to-orange-900/20"
				>
					<div class="flex items-center justify-between gap-4 min-h-12 px-[1.125rem] py-3 border-b border-red-500/10 dark:border-red-400/[.18]">
						<div class="flex items-center gap-3 min-w-0">
							<span class="relative inline-flex w-3 h-3 flex-none items-center justify-center" aria-hidden="true">
								<span class="relative z-[2] w-2 h-2 rounded-full bg-red-500"></span>
								<span
									class="absolute rounded-full inset-[-0.45rem] bg-[radial-gradient(circle,rgba(239,68,68,0.2)_0%,rgba(239,68,68,0)_72%)] animate-[voice-dot-breathe_1.8s_ease-in-out_infinite]"
								></span>
							</span>
							<span
								class="text-[0.8125rem] font-bold leading-none text-red-800 dark:text-red-100/90 whitespace-nowrap overflow-hidden text-ellipsis"
								>{{ props.voiceStatusText }}</span
							>
						</div>
						<div class="inline-flex items-end gap-[0.1875rem] h-[1.125rem] flex-none" aria-hidden="true">
							<span
								class="w-[0.1875rem] rounded-full bg-gradient-to-b from-rose-400 to-red-500 dark:from-red-300 dark:to-rose-400 origin-bottom animate-[voice-wave-rise_1.2s_ease-in-out_infinite] h-[0.45rem] [animation-delay:0s]"
							></span>
							<span
								class="w-[0.1875rem] rounded-full bg-gradient-to-b from-rose-400 to-red-500 dark:from-red-300 dark:to-rose-400 origin-bottom animate-[voice-wave-rise_1.2s_ease-in-out_infinite] h-[0.8rem] [animation-delay:0.12s]"
							></span>
							<span
								class="w-[0.1875rem] rounded-full bg-gradient-to-b from-rose-400 to-red-500 dark:from-red-300 dark:to-rose-400 origin-bottom animate-[voice-wave-rise_1.2s_ease-in-out_infinite] h-[1.05rem] [animation-delay:0.24s]"
							></span>
							<span
								class="w-[0.1875rem] rounded-full bg-gradient-to-b from-rose-400 to-red-500 dark:from-red-300 dark:to-rose-400 origin-bottom animate-[voice-wave-rise_1.2s_ease-in-out_infinite] h-[0.7rem] [animation-delay:0.36s]"
							></span>
							<span
								class="w-[0.1875rem] rounded-full bg-gradient-to-b from-rose-400 to-red-500 dark:from-red-300 dark:to-rose-400 origin-bottom animate-[voice-wave-rise_1.2s_ease-in-out_infinite] h-[0.38rem] [animation-delay:0.48s]"
							></span>
						</div>
					</div>
				</div>

				<div
					v-if="isFileUploadAllowed && attachmentRows.length"
					class="mx-4 flex flex-wrap gap-x-5 gap-y-1 border-b border-base-content/10 px-1 py-2 text-sm text-base-content"
					aria-live="polite"
				>
					<div v-for="row in attachmentRows" :key="row.key" class="flex min-w-0 max-w-full items-center gap-2 py-1">
						<img v-if="row.image" :src="baseURL + row.image" alt="" class="size-5 shrink-0 rounded object-cover" />
						<Document v-else aria-hidden="true" class="size-5 shrink-0 text-base-content/65" />
						<span class="min-w-0 truncate" :title="row.name">{{ row.name }}</span>
						<span
							v-if="row.status"
							class="inline-flex shrink-0 items-center gap-1.5 text-xs"
							:class="row.failed ? 'text-error' : 'text-base-content/65'"
						>
							<span v-if="!row.failed" aria-hidden="true" class="loading loading-dots w-4 motion-reduce:animate-none"></span>
							{{ $t(row.status) }}
						</span>
						<button
							v-if="row.remove"
							type="button"
							class="btn btn-circle btn-ghost btn-xs shrink-0 text-base-content/60"
							:aria-label="$t('aiChatUi.removeAttachment', { name: row.name })"
							@click="row.remove()"
						>
							<Close class="size-3.5" aria-hidden="true" />
						</button>
					</div>
				</div>

				<div class="flex items-center gap-3 px-5 py-3.5">
					<!-- 超级模式开关 - 仅 Agent Skills 显示，位于输入框左侧 -->
					<div v-if="isAgentSkills" class="flex items-center gap-1.5 flex-shrink-0 tooltip tooltip-top" :data-tip="$t('aiChatUi.agentSkillHint')">
						<input
							type="checkbox"
							:checked="superMode"
							class="toggle toggle-primary toggle-sm"
							:disabled="!isFinish || checkingDocker"
							@change="toggleSuperMode"
						/>
						<span class="text-xs text-base-content/70">{{ $t(checkingDocker ? 'aiChatUi.checkingDocker' : 'aiChatUi.superMode') }}</span>
					</div>

					<!-- 输入框 -->
					<div
						v-if="isAgentSkills && superMode"
						class="skill-input min-w-0 flex-1"
						@keydown.enter="onInputKeydown"
						@paste="onPasteAttachments"
						@contextmenu="openSkillMenu"
					>
						<el-mention
							id="chat"
							v-model="content"
							type="textarea"
							prefix="/"
							:rows="1"
							:autosize="{ minRows: 1, maxRows: 5 }"
							resize="none"
							:options="skillOptions"
							:placeholder="placeholder"
							:title="$t('aiChatUi.skillShortcut')"
							:disabled="!isFinish || isParsingFile"
							@select="pickSkill"
						/>
					</div>
					<textarea
						v-else
						v-model="content"
						id="chat"
						ref="textareaRef"
						rows="1"
						@keydown.enter="onInputKeydown"
						@paste="onPasteAttachments"
						@input="adjustHeight"
						:title="$t('aiChatUi.keyboardHint')"
						:placeholder="placeholder"
						:disabled="!isFinish || isParsingFile"
						class="flex-1 block min-w-0 w-full placeholder-shown:truncate placeholder:truncate box-border p-0 text-base leading-6 min-h-6 max-h-32 resize-none overflow-y-auto align-middle transition-colors bg-transparent border-none outline-none text-base-content placeholder:text-base-content/50 dark:placeholder:text-base-content/40 disabled:opacity-50"
					></textarea>

					<!-- 功能按钮区域 -->
					<div class="flex items-center gap-1.5 flex-shrink-0">
						<!-- 文件上传按钮 -->
						<button
							v-if="isFileUploadAllowed"
							:disabled="!isFinish || isUploadingPaste || isParsingFile"
							class="flex items-center justify-center transition-all duration-200 btn btn-ghost btn-sm btn-circle tooltip tooltip-top hover:scale-110 active:scale-95 hover:bg-primary/10 dark:hover:bg-primary/20 hover:text-primary"
							:data-tip="$t('aiChatUi.uploadFile')"
							type="button"
							@click="openFileUploadDialog"
						>
							<svg
								xmlns="http://www.w3.org/2000/svg"
								class="w-5 h-5"
								aria-hidden="true"
								viewBox="0 0 24 24"
								stroke-width="2"
								stroke="currentColor"
								fill="none"
								stroke-linecap="round"
								stroke-linejoin="round"
							>
								<path stroke="none" d="M0 0h24v24H0z" fill="none"></path>
								<path d="M14 3v4a1 1 0 0 0 1 1h4"></path>
								<path d="M17 21h-10a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2h7l5 5v11a2 2 0 0 1 -2 2z"></path>
								<path d="M12 11v6"></path>
								<path d="M9.5 13.5l2.5 -2.5l2.5 2.5"></path>
							</svg>
						</button>

						<!-- 图片上传按钮 -->
						<button
							v-if="isFileUploadAllowed && visionEnabled"
							:disabled="!isFinish || isUploadingPaste"
							class="flex items-center justify-center transition-all duration-200 btn btn-ghost btn-sm btn-circle tooltip tooltip-top hover:scale-110 active:scale-95 hover:bg-primary/10 dark:hover:bg-primary/20 hover:text-primary"
							:data-tip="$t('aiChatUi.uploadImage')"
							type="button"
							@click="openImageUploadDialog"
						>
							<svg
								xmlns="http://www.w3.org/2000/svg"
								class="w-5 h-5"
								aria-hidden="true"
								viewBox="0 0 24 24"
								stroke-width="2"
								stroke="currentColor"
								fill="none"
								stroke-linecap="round"
								stroke-linejoin="round"
							>
								<path stroke="none" d="M0 0h24v24H0z" fill="none"></path>
								<path d="M15 8h.01"></path>
								<path d="M3 6a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-12z"></path>
								<path d="M3 16l5 -5c.928 -.893 2.072 -.893 3 0l5 5"></path>
								<path d="M14 14l1 -1c.928 -.893 2.072 -.893 3 0l3 3"></path>
							</svg>
						</button>

						<!-- MCP选择按钮 -->
						<button
							v-if="isMcpSelectionAllowed"
							:disabled="!isFinish"
							class="flex items-center justify-center transition-all duration-200 btn btn-ghost btn-sm btn-circle tooltip tooltip-top hover:scale-110 active:scale-95 hover:bg-primary/10 dark:hover:bg-primary/20 hover:text-primary"
							:data-tip="$t('aiChatUi.mcpServices')"
							type="button"
							@click="onOpenMcp"
						>
							<svg
								fill="currentColor"
								fill-rule="evenodd"
								class="w-5 h-5"
								style="flex: none; line-height: 1"
								viewBox="0 0 24 24"
								width="1em"
								xmlns="http://www.w3.org/2000/svg"
							>
								<title>ModelContextProtocol</title>
								<path
									d="M15.688 2.343a2.588 2.588 0 00-3.61 0l-9.626 9.44a.863.863 0 01-1.203 0 .823.823 0 010-1.18l9.626-9.44a4.313 4.313 0 016.016 0 4.116 4.116 0 011.204 3.54 4.3 4.3 0 013.609 1.18l.05.05a4.115 4.115 0 010 5.9l-8.706 8.537a.274.274 0 000 .393l1.788 1.754a.823.823 0 010 1.18.863.863 0 01-1.203 0l-1.788-1.753a1.92 1.92 0 010-2.754l8.706-8.538a2.47 2.47 0 000-3.54l-.05-.049a2.588 2.588 0 00-3.607-.003l-7.172 7.034-.002.002-.098.097a.863.863 0 01-1.204 0 .823.823 0 010-1.18l7.273-7.133a2.47 2.47 0 00-.003-3.537z"
								></path>
								<path
									d="M14.485 4.703a.823.823 0 000-1.18.863.863 0 00-1.204 0l-7.119 6.982a4.115 4.115 0 000 5.9 4.314 4.314 0 006.016 0l7.12-6.982a.823.823 0 000-1.18.863.863 0 00-1.204 0l-7.119 6.982a2.588 2.588 0 01-3.61 0 2.47 2.47 0 010-3.54l7.12-6.982z"
								></path>
							</svg>
						</button>

						<!-- 添加功能按钮 - 仅在特定知识库显示 -->
						<button
							v-if="isAdvancedFeaturesAllowed"
							:disabled="!isFinish"
							class="flex items-center justify-center transition-all duration-200 btn btn-ghost btn-sm btn-circle tooltip tooltip-top hover:scale-110 active:scale-95 hover:bg-primary/10 dark:hover:bg-primary/20 hover:text-primary"
							:data-tip="$t('aiChatUi.moreFunctions')"
							type="button"
							@click="onOpenDialog"
						>
							<svg
								xmlns="http://www.w3.org/2000/svg"
								class="w-5 h-5"
								aria-hidden="true"
								viewBox="0 0 24 24"
								stroke-width="2"
								stroke="currentColor"
								fill="none"
								stroke-linecap="round"
								stroke-linejoin="round"
							>
								<path stroke="none" d="M0 0h24v24H0z" fill="none"></path>
								<path d="M12 5l0 14"></path>
								<path d="M5 12l14 0"></path>
							</svg>
						</button>

						<!-- 语音输入按钮 -->
						<button
							:disabled="!isFinish || props.isVoiceProcessing"
							:class="[
								'relative flex items-center justify-center transition-all duration-200 btn btn-ghost btn-sm btn-circle tooltip tooltip-top hover:scale-110 active:scale-95',
								props.isVoiceRecording
									? 'text-error bg-error/10 dark:bg-error/20 shadow-lg shadow-error/20 dark:shadow-error/10'
									: 'hover:bg-primary/10 dark:hover:bg-primary/20 hover:text-primary',
							]"
							type="button"
							@click="onOpenAudio"
						>
							<span v-if="props.isVoiceRecording" class="absolute inset-0 rounded-full bg-error/20 dark:bg-error/30 animate-ping"></span>
							<svg
								t="1723604425873"
								class="relative z-10 w-5 h-5"
								viewBox="0 0 1024 1024"
								version="1.1"
								xmlns="http://www.w3.org/2000/svg"
								p-id="4335"
								width="256"
								height="256"
							>
								<!-- 语音图标SVG路径 -->
								<path
									d="M483.363 517.9h-53.357v53.348h53.357V517.9z m-160.051 0v53.348h53.348V517.9h-53.348z m213.398 53.348h53.348V517.9H536.71v53.348z m160.051 0V517.9h-53.347v53.348h53.347z m-266.755 53.365v53.348h53.357v-53.348h-53.357z m-106.694 0l19.802 53.348h33.545v-53.348h-53.347z m213.398 53.348h53.348v-53.348H536.71v53.348z m-106.704 69.748l53.357 10.273v-26.674h-53.357v16.401z m106.704 5.514l53.348-8.576v-13.338H536.71v21.914z m106.704-75.262h38.922l14.425-53.348h-53.347v53.348zM536.71 464.553h-53.347V517.9h53.347v-53.347z m-106.704 0h-53.347V517.9h53.347v-53.347zM590.058 517.9h53.356v-53.347h-53.356V517.9zM483.363 624.613h53.347v-53.365h-53.347v53.365z m-53.357-53.365h-53.347v53.365h53.347v-53.365z m160.052 53.365h53.356v-53.365h-53.356v53.365z m-106.695 53.348v53.348h53.347v-53.348h-53.347z m-106.704 0v36.746l53.347 16.602v-53.348h-53.347z m213.399 53.348l53.356-17.449v-35.898h-53.356v53.347z m106.703-160.061v53.365l17.414-35.896v-17.469h-17.414zM536.71 464.553h53.348v-53.348H536.71v53.348z m160.051 0v-53.348h-53.347v53.348h53.347z m-213.398-53.347h-53.357v53.348h53.357v-53.348z m-160.051 0v53.348h53.348v-53.348h-53.348z m106.694-53.348h-53.347v53.348h53.347v-53.348z m106.704 0h-53.347v53.348h53.347v-53.348z m53.348 53.348h53.356v-53.348h-53.356v53.348z m-53.348-53.348h53.348v-53.347H536.71v53.347z m160.051 0v-53.347h-53.347v53.347h53.347z m-213.398-53.347h-53.357v53.347h53.357v-53.347z m-160.051 0v53.347h53.348v-53.347h-53.348z m106.694-53.347h-53.347v53.347h53.347V144.45z m106.704 53.347V144.45h-53.347v53.347h53.347z m53.348 0h53.356V144.45h-53.356v53.347z m0-53.347V91.103H536.71v53.347h53.348z m106.703 0l-53.347-53.347v53.347h53.347z m-213.398 0V91.103h-53.357v53.347h53.357zM363.58 104.846l-40.269 39.604h53.348V91.103l-13.079 13.743z m173.13-67.091h-53.347v53.348h53.347V37.755zM430.006 64.429l-26.674 13.337-26.673 13.337h53.347V64.429zM624.092 78.08l-34.034-13.65v26.674h53.356L624.092 78.08z"
									fill="currentColor"
									p-id="4336"
								></path>
								<path
									d="M847.257 554.738c0-16.934-5.533-27.965-15.551-27.965-10.938 0-15.568 11.031-15.568 27.965 0 162.92-169.403 303.777-306.166 303.777-155.836 0-305.77-152-305.77-304.184 0-16.934-9.233-21.527-15.098-21.527-6.42 0-16.427 5-16.427 21.934 0 175.906 151.252 320.232 323.128 335.746v72.512h-169.81c-16.952 0-30.667 5.609-30.667 18.281 0 11.824 13.715 15.365 30.667 15.365h367.953c16.953 0 30.667-2.951 30.667-15.346 0-13.283-13.714-18.301-30.667-18.301H526.499v-72.512c171.877-15.512 320.758-159.838 320.758-335.745zM509.972 769.383c118.547 0 214.644-96.125 214.644-214.645V248.12c0-118.537-96.097-214.644-214.644-214.644-118.546 0-214.644 96.106-214.644 214.644v306.619c0 118.519 96.097 214.644 214.644 214.644zM328.163 248.12c0-101.197 75.852-183.248 181.809-183.248 97.397 3.247 180.73 75.262 183.387 183.248v306.619c0 97.971-73.104 185.332-183.387 185.332-110.394 0-181.809-85.408-181.809-185.332V248.12z"
									fill="currentColor"
									p-id="4337"
								></path>
							</svg>
						</button>

						<!-- 联网搜索切换按钮 - 仅在特定知识库显示 -->
						<button
							v-if="isWebSearchAllowed"
							:disabled="!isFinish"
							:class="[
								'btn btn-sm btn-circle tooltip tooltip-top hover:scale-110 active:scale-95 transition-all duration-200 flex items-center justify-center',
								isReasoningMode
									? 'btn-primary shadow-lg dark:shadow-primary/30'
									: 'btn-ghost hover:bg-primary/10 dark:hover:bg-primary/20 hover:text-primary',
							]"
							:data-tip="$t('aiChatUi.webSearch')"
							type="button"
							@click="toggleReasoningMode"
						>
							<svg
								t="1739106263731"
								class="w-5 h-5"
								viewBox="0 0 1024 1024"
								version="1.1"
								xmlns="http://www.w3.org/2000/svg"
								p-id="4278"
								width="256"
								height="256"
							>
								<!-- 联网搜索图标SVG路径 -->
								<path
									d="M518.559767 990.705821a481.102936 481.102936 0 0 0 66.717634-5.439807C709.113009 877.10985 789.110171 705.435939 789.110171 512.0028s-79.997163-365.10705-203.83277-473.263214a481.102936 481.102936 0 0 0-66.717634-5.439807c141.914966 95.996595 237.431579 274.550262 237.431579 478.703021s-95.516612 382.546432-237.431579 478.703021zM498.400482 990.705821a483.182862 483.182862 0 0 1-66.397645-5.439807C307.847241 877.10985 227.850078 705.435939 227.850078 512.0028S307.847241 146.89575 432.002837 38.739586a483.182862 483.182862 0 0 1 66.717634-5.439807C356.485516 129.456368 260.968904 307.850041 260.968904 512.0028s95.516612 382.546432 237.431578 478.703021z"
									fill="currentColor"
									p-id="4279"
								></path>
								<path
									d="M512 805.272398a509.421931 509.421931 0 0 0-287.989785 88.956845c9.439665 7.199745 19.359313 13.919506 29.278961 20.479273a478.223038 478.223038 0 0 1 518.381614 0c9.919648-6.559767 19.839296-13.279529 29.278961-20.479273A509.421931 509.421931 0 0 0 512 805.272398zM512 218.573207A509.421931 509.421931 0 0 1 224.010215 129.616363c9.439665-7.199745 19.359313-13.919506 29.278961-20.31928A476.783089 476.783089 0 0 0 512 185.454382a476.783089 476.783089 0 0 0 259.190807-76.157299c9.919648 6.399773 19.839296 13.119535 29.278961 20.31928A509.421931 509.421931 0 0 1 512 218.573207zM6.737921 495.36339h984.125094v33.118825H6.737921z"
									fill="currentColor"
									p-id="4280"
								></path>
								<path
									d="M970.863725 285.130847a14.559484 14.559484 0 0 0-1.119961-2.239921v-0.799971l-1.279954-1.599944a15.999433 15.999433 0 0 0-26.879047 18.879331A478.863015 478.863015 0 0 1 512 990.865815c-175.993758 0-335.988083-104.956277-418.865143-246.871244a15.999433 15.999433 0 0 0-15.999433-11.039608 15.999433 15.999433 0 0 0-15.999432 15.999433 17.599376 17.599376 0 0 0 1.599943 7.199744A504.142119 504.142119 0 0 0 512 1023.984641a511.981841 511.981841 0 0 0 458.863725-738.853794zM63.055923 678.876881H64.015889A447.984111 447.984111 0 0 1 33.136985 512.0028 478.703021 478.703021 0 0 1 879.986948 205.933656a15.999433 15.999433 0 0 0 26.239069-20.159285v-1.919932A504.782096 504.782096 0 0 0 512 0.020959 511.981841 511.981841 0 0 0 0.018159 512.0028a555.98028 555.98028 0 0 0 31.998865 177.91369 16.799404 16.799404 0 0 0 33.118826-3.839864 15.999433 15.999433 0 0 0-2.079927-7.199745z"
									fill="currentColor"
									p-id="4281"
								></path>
								<path
									d="M927.985246 240.332436m-16.63941 0a16.63941 16.63941 0 1 0 33.278819 0 16.63941 16.63941 0 1 0-33.278819 0Z"
									fill="currentColor"
									p-id="4282"
								></path>
								<path d="M489.120811 11.220562h35.678735v993.56476h-35.678735z" fill="currentColor" p-id="4283"></path>
							</svg>
						</button>
					</div>

					<!-- 分隔线 -->
					<div
						class="h-6 mx-1 my-0 divider divider-horizontal before:bg-base-300/50 dark:before:bg-base-300/30 after:bg-base-300/50 dark:after:bg-base-300/30"
					></div>

					<!-- 发送按钮 -->
					<button
						type="submit"
						:disabled="!isFinish || props.isVoiceProcessing || isUploadingPaste || isParsingFile"
						@click="onSendMessage"
						class="flex items-center justify-center flex-shrink-0 transition-all duration-200 shadow-lg btn btn-primary btn-sm btn-circle dark:shadow-primary/30 hover:shadow-xl dark:hover:shadow-primary/40 hover:scale-110 active:scale-95 disabled:opacity-50 disabled:hover:scale-100"
					>
						<svg
							xmlns="http://www.w3.org/2000/svg"
							class="w-5 h-5"
							aria-hidden="true"
							viewBox="0 0 24 24"
							stroke-width="2"
							stroke="currentColor"
							fill="none"
							stroke-linecap="round"
							stroke-linejoin="round"
						>
							<path stroke="none" d="M0 0h24v24H0z" fill="none"></path>
							<path d="M10 14l11 -11"></path>
							<path d="M21 3l-6.5 18a.55 .55 0 0 1 -1 0l-3.5 -7l-7 -3.5a.55 .55 0 0 1 0 -1l18 -6.5"></path>
						</svg>
					</button>
				</div>
			</div>
		</div>
	</div>

	<!-- 文件上传对话框 -->
	<el-dialog v-model="fileUploadDialogVisible" width="500px">
		<Upload
			ref="fileUploadRef"
			v-model="fileUrls"
			:file-size="attachmentFileSize"
			:limit="remainingAttachmentSlots"
			:file-type="allowedFileTypes"
			@change="handleFileUploadChange"
		/>
		<template #footer>
			<div class="flex justify-end gap-2">
				<el-button @click="fileUploadDialogVisible = false">{{ $t('common.cancelButtonText') }}</el-button>
				<el-button type="primary" @click="confirmFileUpload">{{ $t('common.confirmButtonText') }}</el-button>
			</div>
		</template>
	</el-dialog>

	<!-- 图片上传对话框 -->
	<el-dialog v-model="imageUploadDialogVisible" width="500px">
		<Upload
			ref="imageUploadRef"
			v-model="imageUrls"
			:file-size="attachmentFileSize"
			:limit="remainingAttachmentSlots"
			:file-type="allowedImageTypes"
			@change="handleImageUploadChange"
		/>
		<template #footer>
			<div class="flex justify-end gap-2">
				<el-button @click="imageUploadDialogVisible = false">{{ $t('common.cancelButtonText') }}</el-button>
				<el-button type="primary" @click="confirmImageUpload">{{ $t('common.confirmButtonText') }}</el-button>
			</div>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { Close, Document } from '@element-plus/icons-vue';
import { i18n } from '/@/i18n';
import { useAsyncState } from '@vueuse/core';
import { list as listSkills } from '/@/api/knowledge/aiSkills';
import { checkAgentDocker } from '/@/api/knowledge/chat';

import type { FileBase64 } from '/@/types/knowledge/chat';
import Upload from '/@/components/Upload/index.vue';
import { getUploadValidationError } from '/@/components/Upload/uploadFile';
import { getClipboardFiles, uploadClipboardFile } from '../ts/clipboardAttachments';
import { useMessage } from '/@/hooks/message';
import { useKnowledgeListener } from '../ts/useKnowledgeEvent';
import { embedDocument } from '/@/api/knowledge/aiDocument';
import other from '/@/utils/other';

interface UploadedFileItem {
	name?: string;
	url?: string;
	fileUrl?: string;
	fileSize?: number;
	fileName?: string;
}

const { selectedKnowledge } = useKnowledgeListener();

const props = defineProps({
	placeholder: {
		type: String,
		default: 'Your message...',
	},
	messageContent: {
		type: String,
		default: '',
	},
	isVoiceRecording: {
		type: Boolean,
		default: false,
	},
	isVoiceProcessing: {
		type: Boolean,
		default: false,
	},
	voiceStatusText: {
		type: String,
		default: '',
	},
	isReasoningMode: {
		type: Boolean,
		default: false,
	},
	isFinish: {
		type: Boolean,
		default: true,
	},
	superMode: {
		type: Boolean,
		default: false,
	},
	visionEnabled: {
		type: Boolean,
		default: false,
	},
});

const emit = defineEmits<{
	sendMessage: [];
	selectSkill: [payload: { skillId: string; skillNames: string[] }];
	openDialog: [];
	openAudio: [content: string];
	openMcp: [];
	'update:messageContent': [value: string];
	'update:isReasoningMode': [value: boolean];
	'update:superMode': [value: boolean];
}>();

const content = ref(props.messageContent);
const textareaRef = ref<HTMLTextAreaElement>();
const uploadedFiles = defineModel<FileBase64[]>('files', { default: () => [] });
const uploadedImages = defineModel<FileBase64[]>('images', { default: () => [] });
const parsingFile = shallowRef<FileBase64>();
const isParsingFile = computed(() => !!parsingFile.value);
const uploadingFiles = shallowRef<File[]>([]);
const failedFile = ref<FileBase64>();
const isUploadingPaste = computed(() => uploadingFiles.value.length > 0);
const clearAttachmentStatus = () => {
	parsingFile.value = undefined;
	failedFile.value = undefined;
};
defineExpose({ isUploadingPaste, isParsingFile, clearAttachmentStatus });
const pasteController = new AbortController();
onBeforeUnmount(() => {
	pasteController.abort();
	parsingFile.value = undefined;
});
const fileUploadRef = ref();
const imageUploadRef = ref();
const fileUploadDialogVisible = ref(false);
const imageUploadDialogVisible = ref(false);
const fileUrls = ref('');
const imageUrls = ref('');
const pendingFileItems = ref<UploadedFileItem[]>([]);
const pendingImageItems = ref<UploadedFileItem[]>([]);
const { error, success } = useMessage();

const knowledgeId = computed(() => selectedKnowledge.value?.id);
const isFileUploadAllowed = computed(() => ['0', '-10'].includes(knowledgeId.value ?? ''));
const isAdvancedFeaturesAllowed = computed(() => ['0', '-1', '-2', '-6', '-10'].includes(knowledgeId.value ?? ''));
const isWebSearchAllowed = computed(() => ['0', '-7'].includes(knowledgeId.value ?? ''));
const isMcpSelectionAllowed = computed(() => knowledgeId.value === '-8');
const isAgentSkills = computed(() => knowledgeId.value === '-10');
interface ChatSkill {
	skillId: string | number;
	name: string;
	skillEnabled: string;
}

const { state: skillOptions, execute: loadSkills } = useAsyncState(
	async () => {
		const { data } = await listSkills();
		return (data as ChatSkill[]).filter((skill) => skill.skillEnabled === '1').map((skill) => ({ value: skill.name, id: String(skill.skillId) }));
	},
	[],
	{ immediate: false }
);

watch(
	() => isAgentSkills.value && props.superMode,
	(enabled) => {
		if (enabled) loadSkills();
	},
	{ immediate: true }
);

const pickSkill = (skill: { id: string; value: string }) => {
	emit('selectSkill', { skillId: skill.id, skillNames: [skill.value] });
};

const openSkillMenu = (event: MouseEvent) => {
	const input = event.target;
	if (!(input instanceof HTMLTextAreaElement) || input.disabled) return;
	event.preventDefault();
	input.focus();
	input.setRangeText('/', input.selectionStart, input.selectionEnd, 'end');
	input.dispatchEvent(new Event('input', { bubbles: true }));
};

const allowedFileTypes = computed(() =>
	isAgentSkills.value
		? ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'txt', 'md', 'csv']
		: ['doc', 'docx', 'txt', 'xls', 'xlsx', 'ppt', 'pptx']
);
const allowedImageTypes = computed(() => (isAgentSkills.value ? ['png', 'jpg', 'jpeg', 'webp'] : ['png', 'jpg', 'jpeg']));
const attachmentFileSize = computed(() => (isAgentSkills.value ? 20 : 1));
const attachmentCount = computed(() => uploadedFiles.value.length + uploadedImages.value.length);
interface AttachmentRow {
	key: string;
	name: string;
	image?: string;
	status?: string;
	failed?: boolean;
	remove?: () => void;
}

const attachmentRows = computed<AttachmentRow[]>(() => {
	const rows: AttachmentRow[] = uploadedFiles.value.map((file, index) => ({
		key: `file-${file.url}`,
		name: file.originalName || file.name,
		status: parsingFile.value?.url === file.url ? 'aiChatUi.attachmentParsing' : undefined,
		remove: () => removeFile(index),
	}));
	for (const [index, image] of uploadedImages.value.entries()) {
		rows.push({ key: `image-${image.url}`, name: image.originalName || image.name, image: image.url, remove: () => removeImage(index) });
	}
	for (const [index, file] of uploadingFiles.value.entries()) {
		rows.push({ key: `upload-${index}`, name: file.name, status: 'aiChatUi.attachmentUploading' });
	}
	if (failedFile.value) {
		const file = failedFile.value;
		rows.push({
			key: `failed-${file.url}`,
			name: file.originalName || file.name,
			status: 'aiChatUi.cannotParseFileTryAgain',
			failed: true,
			remove: () => {
				failedFile.value = undefined;
			},
		});
	}
	return rows;
});
const remainingAttachmentSlots = computed(() => (isAgentSkills.value ? Math.max(5 - attachmentCount.value, 0) : 1));

const checkingDocker = ref(false);
let dockerCheckVersion = 0;

// 切换场景或离开组件后，忽略尚未返回的检查结果。
watch(selectedKnowledge, () => dockerCheckVersion++);
onBeforeUnmount(() => dockerCheckVersion++);

const toggleSuperMode = async (event: Event) => {
	const input = event.target as HTMLInputElement;
	const enabled = input.checked;
	input.checked = props.superMode;
	if (!props.isFinish || checkingDocker.value) return;
	if (!enabled) {
		emit('update:superMode', false);
		return;
	}
	const version = ++dockerCheckVersion;
	checkingDocker.value = true;
	try {
		const result = await checkAgentDocker();
		if (version !== dockerCheckVersion || !props.isFinish) return;
		if (result.data !== true) {
			error(i18n.global.t('aiChatUi.dockerUnavailable'));
			return;
		}
		emit('update:superMode', true);
	} catch {
		if (version === dockerCheckVersion) error(i18n.global.t('aiChatUi.dockerCheckFailed'));
	} finally {
		checkingDocker.value = false;
	}
};

watch(
	() => props.messageContent,
	(newVal) => {
		content.value = newVal;
		// 发送清空或父组件回填内容后，复位 textarea 高度
		nextTick(adjustHeight);
	}
);

watch(
	() => content.value,
	(newVal) => {
		emit('update:messageContent', newVal);
	}
);

const openFileUploadDialog = () => {
	if (!props.isFinish) return;
	if (remainingAttachmentSlots.value === 0) {
		error(i18n.global.t('aiChatUi.uploadNoMoreThan5AttachmentsPerMessage'));
		return;
	}
	fileUploadDialogVisible.value = true;
	fileUrls.value = '';
	pendingFileItems.value = [];
};

const openImageUploadDialog = () => {
	if (!props.isFinish) return;
	if (!props.visionEnabled) {
		error(i18n.global.t('aiChatUi.theCurrentModelDoesNotSupportVisionSelectAnother'));
		return;
	}
	if (remainingAttachmentSlots.value === 0) {
		error(i18n.global.t('aiChatUi.uploadNoMoreThan5AttachmentsPerMessage'));
		return;
	}
	imageUploadDialogVisible.value = true;
	imageUrls.value = '';
	pendingImageItems.value = [];
};

const handleFileUploadChange = (url: string, files: UploadedFileItem[]) => {
	fileUrls.value = url || '';
	pendingFileItems.value = files || [];
};

const handleImageUploadChange = (url: string, files: UploadedFileItem[]) => {
	imageUrls.value = url || '';
	pendingImageItems.value = files || [];
};

const confirmFileUpload = async () => {
	if (!fileUrls.value) {
		error(i18n.global.t('aiChatUi.uploadAFileFirst'));
		return;
	}

	const attachments = buildAttachments(fileUrls.value, pendingFileItems.value);
	if (attachments.length === 0) return;

	fileUploadDialogVisible.value = false;
	await attachDocuments(attachments);
};

const attachDocuments = async (attachments: FileBase64[]) => {
	if (isAgentSkills.value) {
		uploadedFiles.value = [...uploadedFiles.value, ...attachments];
		return;
	}

	uploadedFiles.value = attachments.slice(0, 1);
	const fileData = attachments[0];

	parsingFile.value = fileData;
	failedFile.value = undefined;
	const response = await embedDocument({ url: fileData.url, name: fileData.name }).catch(() => undefined);
	// 已移除或替换的附件不能再更新当前输入框。
	if (parsingFile.value !== fileData) return;
	parsingFile.value = undefined;
	if (!uploadedFiles.value.includes(fileData)) return;
	if (response?.ok) {
		success(i18n.global.t('aiChatUi.fileParsed'));
	} else {
		uploadedFiles.value = [];
		failedFile.value = fileData;
	}
};

const confirmImageUpload = () => {
	if (!imageUrls.value) {
		error(i18n.global.t('aiChatUi.uploadAnImageFirst'));
		return;
	}

	const attachments = buildAttachments(imageUrls.value, pendingImageItems.value);
	attachImages(attachments);
	imageUploadDialogVisible.value = false;
};

const attachImages = (attachments: FileBase64[]) => {
	uploadedImages.value = isAgentSkills.value ? [...uploadedImages.value, ...attachments] : attachments.slice(0, 1);
};

const onPasteAttachments = async (event: ClipboardEvent) => {
	const files = getClipboardFiles(event.clipboardData);
	if (!files.length || !isFileUploadAllowed.value) return;
	event.preventDefault();
	if (!props.isFinish || isParsingFile.value) return;
	if (isUploadingPaste.value) {
		error(i18n.global.t('aiChatUi.uploadingAttachments'));
		return;
	}

	const images: File[] = [];
	const documents: File[] = [];
	for (const file of files) {
		const extension = getFileExtension(file.name);
		const isImage = allowedImageTypes.value.includes(extension) || (!allowedFileTypes.value.includes(extension) && file.type.startsWith('image/'));
		if (isImage) images.push(file);
		else documents.push(file);
	}
	// 和选择文件一样，先检查本次选择的数量，再逐个校验并上传。
	const count = isAgentSkills.value ? files.length : Math.max(images.length, documents.length);
	if (count > remainingAttachmentSlots.value) {
		const message = isAgentSkills.value
			? i18n.global.t('aiChatUi.uploadNoMoreThan5AttachmentsPerMessage')
			: i18n.global.t('uploadValidation.count', { count: remainingAttachmentSlots.value });
		error(message);
		return;
	}
	if (images.length && !props.visionEnabled) {
		error(i18n.global.t('aiChatUi.theCurrentModelDoesNotSupportVisionSelectAnother'));
		images.length = 0;
	}

	const { signal } = pasteController;
	const upload = async (files: File[], fileType: string[], clearFailedDocument = false) => {
		const validFiles = files.filter((file) => {
			const issue = getUploadValidationError(file, { fileType, fileSize: attachmentFileSize.value });
			if (issue) error(i18n.global.t(issue.key, issue.params));
			return !issue;
		});
		if (clearFailedDocument && validFiles.length) failedFile.value = undefined;
		uploadingFiles.value = [...uploadingFiles.value, ...validFiles];
		const results = await Promise.allSettled(validFiles.map((file) => uploadClipboardFile(file, signal)));
		const items: UploadedFileItem[] = [];
		for (const result of results) {
			if (result.status === 'fulfilled') items.push(result.value);
			else if (!signal.aborted) error(result.reason?.msg || result.reason?.message || i18n.global.t('uploadValidation.uploadFailed'));
		}
		return buildAttachments('', items);
	};

	let newImages: FileBase64[];
	let newDocuments: FileBase64[];
	try {
		[newImages, newDocuments] = await Promise.all([
			upload(images, allowedImageTypes.value),
			upload(documents, allowedFileTypes.value, !isAgentSkills.value),
		]);
	} finally {
		uploadingFiles.value = [];
	}
	if (signal.aborted || !props.isFinish || !isFileUploadAllowed.value) return;
	if (newImages.length && props.visionEnabled) attachImages(newImages);
	if (newDocuments.length) await attachDocuments(newDocuments);
};

const buildAttachments = (urlsValue: string, items: UploadedFileItem[]): FileBase64[] => {
	const itemsByUrl = new Map(items.filter((item) => item.url).map((item) => [item.url as string, item]));
	const urls = itemsByUrl.size > 0 ? [...itemsByUrl.keys()] : urlsValue.split(',').filter(Boolean);
	return urls.map((url) => {
		const item = itemsByUrl.get(url);
		const originalName = item?.fileName || item?.name || other.getQueryString(url, 'originalFileName') || 'attachment';
		const storageName = item?.fileUrl || other.getQueryString(url, 'fileName') || originalName;
		return {
			name: storageName,
			originalName,
			type: getFileExtension(originalName),
			size: item?.fileSize || 0,
			url,
		};
	});
};

const removeFile = (index: number) => {
	uploadedFiles.value.splice(index, 1);
	parsingFile.value = undefined;
};

const removeImage = (index: number) => {
	uploadedImages.value.splice(index, 1);
};

// Enter 发送 / Alt+Enter 换行 / IME 选字回车不触发
const onInputKeydown = (e: KeyboardEvent) => {
	if (e.defaultPrevented || e.isComposing) return;
	if (e.altKey) {
		e.preventDefault();
		const el = e.target as HTMLTextAreaElement;
		const start = el.selectionStart;
		content.value = content.value.slice(0, start) + '\n' + content.value.slice(el.selectionEnd);
		nextTick(() => {
			el.setSelectionRange(start + 1, start + 1);
			adjustHeight();
		});
		return;
	}
	e.preventDefault(); // 普通回车：阻止换行
	onSendMessage();
};

// 内容变化时自适应高度
const adjustHeight = () => {
	const el = textareaRef.value;
	if (!el) return;
	el.style.height = 'auto';
	el.style.height = `${el.scrollHeight}px`;
};

onMounted(adjustHeight); // 初始复位为单行，避免浏览器默认多行高度

const onSendMessage = () => {
	if (!props.isFinish || props.isVoiceProcessing || isUploadingPaste.value || isParsingFile.value) return;
	if (!content.value.trim().length) {
		if (isAgentSkills.value && attachmentCount.value > 0) error(i18n.global.t('aiChatUi.enterTaskInstructions'));
		return;
	}
	emit('sendMessage');
};

const onOpenDialog = () => {
	if (!props.isFinish) return;
	emit('openDialog');
};

const onOpenAudio = () => {
	if (!props.isFinish || props.isVoiceProcessing) return;
	emit('openAudio', content.value);
};

const toggleReasoningMode = () => {
	if (!props.isFinish) return;
	emit('update:isReasoningMode', !props.isReasoningMode);
};

const onOpenMcp = () => {
	if (!props.isFinish) return;
	emit('openMcp');
};

const getFileExtension = (fileName: string): string => {
	return fileName.includes('.') ? fileName.split('.').pop()!.toLowerCase() : '';
};
</script>

<style scoped>
.skill-input :deep(.el-textarea__inner) {
	padding: 0;
	border-radius: 0;
	box-shadow: none;
	background: transparent;
	color: inherit;
	font: inherit;
	line-height: 1.5;
}
.skill-input :deep(textarea:placeholder-shown) {
	max-height: 1.5em;
}
.skill-input :deep(textarea:placeholder-shown),
.skill-input :deep(textarea::placeholder) {
	overflow: hidden;
	text-overflow: ellipsis;
	white-space: nowrap;
}

@keyframes voice-dot-breathe {
	0%,
	100% {
		transform: scale(0.88);
		opacity: 0.38;
	}
	50% {
		transform: scale(1.08);
		opacity: 0.88;
	}
}
@keyframes voice-wave-rise {
	0%,
	100% {
		transform: scaleY(0.7);
		opacity: 0.55;
	}
	50% {
		transform: scaleY(1.08);
		opacity: 1;
	}
}
</style>
