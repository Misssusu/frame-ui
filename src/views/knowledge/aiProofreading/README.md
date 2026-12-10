# AI Proofreading Module (智能校对)

## Overview

The `aiProofreading` feature set now consists of a full workspace plus supporting management pages. The main `index.vue` screen handles document editing and AI校对 orchestration, while `history.vue` lists past jobs and `customDict.vue` maintains敏感词与领导人信息 used by the checks.

## Directory Structure

```
pigx-ui-vue/src/views/knowledge/aiProofreading/
├── index.vue            # Proofreading workspace (editor + sidebar + dialogs)
├── index.scss           # Styles for the workspace layout
├── history.vue          # Job history list with quick stats and jump-to-detail
├── customDict.vue       # Custom dictionaries: sensitive words & leader info
├── components/
│   ├── DimensionDialog.vue  # Dimension tree picker for a run
│   ├── JobStatusDialog.vue  # Status/progress display for running jobs
│   ├── ProofreadIssueCard.vue # Grouped issue actions for one or all occurrences
│   └── ProofreadSidebar.vue # Pending, unlocated, and processed comment streams
├── composables/
│   └── useProofreadAnnotations.ts # TinyMCE Core Annotator integration
├── constants/index.ts   # Category templates, status maps, and tips
├── types/index.ts       # Shared hit, group, dimension, and job-state types
├── utils/               # Reserved for shared helpers (currently empty)
└── README.md
```

## Main Workspace (`index.vue`)

- **Document pipeline**: Uploads `.doc/.docx` into a backend document workspace that stores the immutable original and normalized working HTML. The original can be downloaded independently; revised export sends clean current HTML through `exportDocxFromHtml`.
- **Dimension selection**: `DimensionDialog` loads a tree from `fetchProofreadDimensionTree`, persists default selections, and emits the chosen nodes to start a job.
- **Task lifecycle**: A new round is created from the saved working copy. Polling continues independently of `JobStatusDialog`; while a round runs, the editor is read-only and the prior comments are hidden. A failed round restores the prior display.
- **Working state**: Editor changes auto-save after a short idle period. Applying, ignoring, or manually resolving a hit saves immediately. Current block-local offsets are saved with hit states so refreshed workspaces keep their latest exact anchors.
- **Issue presentation**: Every backend result represents one occurrence. The client groups equivalent occurrences into comment cards while preserving independent hit state. Pending, unlocated, and processed results are presented in separate streams without result counts.
- **Annotations**: `useProofreadAnnotations` uses TinyMCE Core Annotator with non-persistent marks. The backend supplies stable block IDs and UTF-16 block-local ranges. Suggestion replacements rebase later anchors by their exact length delta; manual typing synchronizes still-valid anchors from live TinyMCE ranges. Cross-block or text-invalid anchors are marked for manual handling instead of being rebound by fuzzy search.
- **Applying changes**: The current occurrence is the default scope; “全部应用” is limited to the current group. Text changes and matching hit-state changes share one TinyMCE undo unit, including overlapping hits marked as affected.

## Supporting Pages

- **History (`history.vue`)**: Fetches stats and paginated jobs through `fetchProofreadHistoryPage`, provides filters, Excel export, and routes to `index.vue` with `jobId` for in-place replay.
- **Custom dictionaries (`customDict.vue`)**: Two tabs backed by `/@/api/knowledge/aiProofreading`:
  - Sensitive words (`fetchSensitiveWordPage`, `create/update/deleteSensitiveWord`, `matchSensitiveWord`) with batch delete, testing, and export.
  - Leader info (`fetchProofreadLeaderPage`, `create/update/deleteProofreadLeader`) with sorting support and exports.
  Both tabs reuse the `useTable` hook for pagination/filters.

## Usage

The route `/knowledge/aiProofreading` renders `index.vue`; `/knowledge/aiProofreading/history` and `/knowledge/aiProofreading/customDict` render the supporting pages. Importing the main workspace directly also works:

```vue
<template>
  <AiProofreading />
  <!-- optionally pass jobId via the router query to preload history -->
</template>

<script setup lang="ts">
import AiProofreading from '/@/views/knowledge/aiProofreading/index.vue';
</script>
```
