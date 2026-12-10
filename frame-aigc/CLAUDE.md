# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Module Overview

**pigx-aigc** is the AI Generated Content (AIGC) module of the PIGX platform. It provides comprehensive AI capabilities including:

- **Knowledge Base Management** - Document parsing, vectorization, and intelligent retrieval (RAG)
- **AI Workflows** - Visual AI workflow orchestration with drag-and-drop nodes
- **Multi-modal AI** - LLM chat, image generation, OCR, TTS, video generation
- **MCP Integration** - Model Context Protocol support for external tool integration
- **AI Agents** - Dify, Coze, Claude Agent SDK integration

## Module Structure

```
pigx-aigc/
├── pom.xml                      # Aggregator pom (packaging: pom)
├── pigx-aigc-api/               # Public API module
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/pig4cloud/pigx/aigc/
│       │   ├── entity/              # Database entities (33 files)
│       │   ├── dto/                 # Data transfer objects (80 files)
│       │   ├── constant/            # Constants and enums
│       │   ├── annotation/          # Custom annotations (FieldPrompt)
│       │   └── feign/               # Feign clients (RemoteAigcService)
│       └── resources/META-INF/spring/
│           └── org.springframework.cloud.openfeign.FeignClient.imports
└── pigx-aigc-biz/               # Business logic module
    ├── pom.xml
    ├── Dockerfile
    └── src/main/
        ├── java/com/pig4cloud/pigx/aigc/
        │   ├── PigxAigcApplication.java  # Application entry
        │   ├── controller/      # REST API controllers (34 files)
        │   ├── service/         # Business logic services (55 files)
        │   ├── mapper/          # MyBatis mappers (33 files)
        │   ├── config/          # Spring configuration
        │   └── support/         # Core AI processing logic
        └── resources/
            ├── mapper/          # MyBatis XML mappings
            ├── forms/           # Form configurations
            ├── rules/           # LiteFlow rules
            └── application.yml  # Application config
```

## Technology Stack

- **Java 17** with Spring Boot 4.1.0
- **AI Frameworks**: LangChain4j 1.17.0, Spring AI 2.0.0
- **Document Processing**: Apache Tika 3.3.1, POI 5.4.1
- **Workflow Engine**: Custom AI Flow engine (reactive streaming) + LiteFlow 2.16.0
- **Database**: MyBatis-Plus with MySQL
- **Vector Storage**: Milvus, Pgvector, Chroma, Qdrant

## Package Structure

Base package: `com.pig4cloud.pigx.aigc`

```
com.pig4cloud.pigx.aigc/
├── entity/              # Database entities (in pigx-aigc-api)
├── dto/                 # DTOs (in pigx-aigc-api)
├── enums/               # Enums (in pigx-aigc-api)
├── controller/          # REST controllers (in pigx-aigc-biz)
├── service/             # Services (in pigx-aigc-biz)
├── mapper/              # MyBatis mappers (in pigx-aigc-biz)
├── config/              # Spring configuration (in pigx-aigc-biz)
└── support/             # Core AI logic (in pigx-aigc-biz)
    ├── flow/            # AI Workflow engine
    │   ├── core/        # FlowContextHolder, exceptions
    │   ├── model/       # Flow DSL definitions
    │   │   ├── processor/   # Node processors (LLM, RAG, OCR, etc.)
    │   │   └── nodes/       # Node configuration models
    │   └── constants/   # Flow-related constants
    ├── handler/         # Document and data handlers
    │   ├── parse/       # Document parsers (PDF, Word, etc.)
    │   ├── source/      # Data source handlers
    │   └── rag/         # RAG strategy implementations
    ├── provider/        # AI model providers
    ├── rule/            # AI chat rules (VectorChatRule, McpChatRule)
    ├── function/        # LLM function calling tools
    └── util/            # Utilities
```

## AI Workflow System

### Architecture Overview

The AI Workflow system (`support/flow/`) is a reactive streaming-based orchestration engine that executes visual AI workflows defined in JSON DSL format.

**Key Components**:

1. **FlowContextHolder** (`support/flow/core/FlowContextHolder.java`)
    - Central context for workflow execution
    - Manages variables, parameters, and execution state
    - **Streaming Helpers**:
        - `sendStreamContent(String content)` - Send streaming content fragments
        - `sendStreamEnd(AiNodeDefinition node, Integer tokens)` - Send completion signal
        - `sendStreamError(String error)` - Send error notifications
    - Thread-safe variable storage with node-scoped namespacing

2. **Node Processors** (`support/flow/model/processor/`)
    - Each node type has a dedicated processor (implements `AiNodeProcessor`)
    - Current processors:
        - `LLMNodeProcessor` - LLM chat with streaming support
        - `RagNodeExecutor` - Knowledge base retrieval + generation
        - `OcrNodeExecutor` - OCR image recognition
        - `MCPNodeProcessor` - MCP tool invocation
        - `StructuredNodeProcessor` - JSON structured output
        - `HttpNodeProcessor`, `TextNodeProcessor`, etc.

3. **Flow Execution** (`AiDefaultAiFlowProcessor`)
    - DFS (Depth-First Search) node execution
    - Branch handling (switch/question nodes)
    - Cycle detection and error handling

### Streaming Implementation Pattern

**CORRECT** pattern for streaming nodes:

```java
// In doExecute() method
context.sendStreamContent(contentFragment);  // Send each fragment

// On completion
context.sendStreamEnd(node, tokens);  // Auto-handles node status, duration, tokens

// On error
context.sendStreamError(errorMessage);  // Auto-handles error state
```

### Adding New Node Types

1. Create node configuration class in `support/flow/model/nodes/`
2. Create processor class in `support/flow/model/processor/` implementing `AbstractNodeProcessor`
3. Use `@Component(NodeTypeConstants.YOUR_TYPE)` annotation
4. For streaming nodes, use `FlowContextHolder` streaming helpers
5. Register node type constant in `NodeTypeConstants`

## RAG (Retrieval Augmented Generation)

### Components

- **VectorChatRule** - Main RAG orchestration (reactive streaming)
- **EmbeddingProvider** - Text embedding generation
- **AiSliceService** - Document chunking and vector storage
- **Reranker** - Result reranking for improved relevance

### RAG Flow

1. User query -> Embedding generation
2. Vector similarity search in knowledge base
3. Retrieve top-K chunks
4. Optional reranking
5. Construct prompt with context
6. Stream LLM response

## Code Style and Conventions

### Naming Conventions

- **Entities**: Prefix with `Ai` (e.g., `AiFlow`, `AiModel`)
- **DTOs**: Suffix with `DTO` (e.g., `AiFlowExecuteDTO`)
- **Services**: Suffix with `Service` + `Impl` for implementations
- **Processors**: Suffix with `Processor` or `Executor`
- **Handlers**: Suffix with `Handler`

### Logging

- Use `@Slf4j` (Lombok) for logging
- Log levels:
    - `log.error()` - Exceptions and critical failures
    - `log.warn()` - Recoverable issues
    - `log.info()` - Important state changes
    - `log.debug()` - Detailed diagnostic info

## Configuration

Configuration is managed through:

1. **Nacos Config Server** - Centralized configuration (production)
2. **application.yml** - Local development config
3. **@ConfigurationProperties** - Type-safe config classes in `config/properties/`

**Nacos DataId**: `pigx-aigc-biz-{profile}.yml`

Key configuration prefixes:

- `ai.knowledge.*` - General AI settings
- `ai.connection.*` - AI model connection settings
- `ai.vision.*` - Vision model settings
- `ai.websearch.*` - Web search integration

## Dependencies

### Core AI Libraries

- **LangChain4j 1.17.0** - AI orchestration framework
    - Chat models, embeddings, memory management
    - Function calling, MCP support
- **Spring AI 2.0.0** - Spring-native AI integration
    - Vector stores, embeddings
    - Reactive streaming support

### AI Agent SDKs

- **Dify SDK** - Dify workflow integration
- **Coze SDK** - Coze bot integration
- **Claude Agent SDK** - Claude agent integration

### Document Processing

- **Apache Tika 3.3.1** - Universal document parser
- **Apache POI 5.4.1** - Office document handling
- **EasyWord** - Advanced Word document processing

### Vector Stores

Supported vector databases:

- Milvus (default)
- Pgvector (PostgreSQL extension)
- Chroma
- Qdrant

## Database Schema

Key tables (prefix: `ai_`):

- `ai_flow` - Workflow definitions
- `ai_dataset` - Knowledge base metadata
- `ai_slice` - Document chunks (with embeddings)
- `ai_model` - AI model configurations
- `ai_mcp_config` - MCP server configurations

## External Dependencies

**Required Services**:

- MySQL/PostgreSQL database
- Redis (caching and session)
- Nacos (service discovery and config)
- Vector database (Milvus/Pgvector/Chroma/Qdrant)

**Optional Services**:

- Unstructured API (advanced document parsing)
- OCR services (Paddle OCR, UmiOCR)

## Build Commands

```bash
# Build the module
cd /path/to/pigx
mvn clean compile -pl pigx-aigc -am -DskipTests

# Run the application
mvn -pl pigx-aigc/pigx-aigc-biz spring-boot:run
```

## Recent Changes

**2025-01-27: Module Rename and Split**

- Renamed from `pigx-knowledge` to `pigx-aigc`
- Split into `pigx-aigc-api` and `pigx-aigc-biz` submodules
- Package renamed from `com.pig4cloud.pigx.knowledge` to `com.pig4cloud.pigx.aigc`
- Application class renamed to `PigxAigcApplication`
- Nacos dataId changed to `pigx-aigc-biz-*.yml`

## Behavioral Guidelines

The following four rules apply to all tasks and take precedence over other default behaviors.

### 1. Think Before Coding

- When requirements are ambiguous, ask first — never make silent assumptions
- If a simpler solution exists, say so explicitly rather than quietly picking a direction
- When something is unclear, surface the confusion instead of pushing forward with guesswork

### 2. Prefer Simplicity

- Use the minimum code needed to solve the current problem; add nothing unrequested
- Do not introduce abstractions for one-off code or design for hypothetical future needs
- Ask yourself: would a senior engineer call this over-engineered?

### 3. Surgical Changes

- Only touch what the task requires; do not refactor adjacent code as a side effect
- Do not alter style or structure unrelated to the current task
- Every changed line must trace directly to a stated requirement

### 4. Goal-Driven Execution

- Convert vague instructions into verifiable goals — prefer tests as the success criterion
- "Fix a bug" → write a failing test that reproduces it, then make it pass
- "Add validation" → write tests covering invalid inputs, then make them pass
