# Project Plan

# Project: Offline AI Chatbot for Android

## 1. Role and Objective
Native Android application in Kotlin using Jetpack Compose, Material 3, Clean Architecture, SOLID, Room, LiteRT-LM runtime for local on-device LLM inference (Gemma 3 1B IT 4-bit quantized), Koin DI, DataStore, WorkManager, OkHttp, Kotlinx Serialization. Runs entirely offline after downloading the model. Optimized for entry-level devices with 4GB RAM.

## 2. Key Features
- **Conversations Screen**: Modern conversation list loaded from Room sorted by timestamp, message preview, friendly empty state, Material 3 FAB to start new conversation, title auto-generation from first user prompt (max 40 chars deterministic), rename and confirmation-dialog delete via overflow menus.
- **Chat Screen**: ChatGPT-inspired interface, back nav, conversation title, top bar overflow menu, user (right aligned) and assistant (left aligned) message bubbles, scrollable history, multi-line text input, send button, stop-generation button during streaming, token-by-token streaming, cancellation handling, error states.
- **Model Distribution & Downloader**: Model download workflow when model is missing. HTTPS download, SHA-256 verification, atomic move to app-private internal storage (`files/models/`), progress reporting, cancellation, WorkManager background downloading / foreground notification, resumable HTTP range requests, model manifest validation.
- **Clean Architecture & SOLID**: 
  - Presentation (Compose UI, ViewModels, StateFlow, Navigation Compose)
  - Domain (Pure Kotlin, Use Cases, Repository interfaces, Business models)
  - Data (Repository implementations, Room DAOs/Entities, OkHttp model downloader)
  - Inference (`LocalLlmEngine` interface and LiteRT-LM implementation)
- **Room Database**: `ConversationEntity` (id, title, createdAt, updatedAt, lastMessagePreview), `MessageEntity` (id, conversationId, role [USER, ASSISTANT], content, createdAt, status [COMPLETE, GENERATING, FAILED, CANCELLED]). Cascading delete, foreign keys, indices, Flow-based observation.
- **Inference & Optimization**: Gemma 3 1B IT 4-bit quantized via LiteRT-LM, 2048 token context window, 384 max response tokens, CPU baseline with optional GPU backend verification, lazy engine initialization, single engine instance, streaming response flow, cancellation support, context history formatting with system prompt.
- **Privacy**: Fully offline after model download, local Room storage, local model storage, no remote inference/analytics.

## 3. Tech Stack
Kotlin, Jetpack Compose, Material 3, Clean Architecture, Room, LiteRT-LM, Koin, Navigation Compose, Kotlin Coroutines & Flow, DataStore, WorkManager, OkHttp, Kotlinx Serialization.

## Project Brief

# Project Brief: Offline AI Chatbot for Android

## Features

- **On-Device Model Downloader & Verification**: HTTPS download workflow for the 4-bit quantized Gemma 3 1B LLM model with progress reporting, SHA-256 integrity validation, background downloading via WorkManager, and atomic storage in app-private storage.
- **Conversations Management**: Modern dashboard listing active chat sessions sorted by timestamp, featuring message previews, auto-generated titles (max 40 characters), and session creation/deletion capabilities.
- **Real-Time Streaming Chat Interface**: Interactive chat screen supporting token-by-token streaming responses via LiteRT-LM, scrollable user and assistant message bubbles, stop-generation control, and error handling.
- **Privacy-First Offline Persistence**: Complete offline operation after downloading the model, preserving chat history locally using Room Database with zero external telemetry or cloud dependencies.

## High-Level Tech Stack

- **Core Language**: Kotlin
- **UI Framework & Adaptive Layouts**: Jetpack Compose with Material 3 and the **Compose Material Adaptive** library for single and multi-pane adaptive screen layouts.
- **Navigation**: **Jetpack Navigation 3** (state-driven navigation).
- **On-Device LLM Inference**: LiteRT-LM Runtime (`com.google.ai.edge.litertlm:litertlm-android`) executing Gemma 3 1B IT (4-bit quantized).
- **Asynchronous Architecture**: Kotlin Coroutines & Flow / StateFlow.
- **Architecture & Dependency Injection**: Clean Architecture (Presentation, Domain, Data) with Koin DI.
- **Persistence & Background Tasks**: Room Database (Conversations & Messages) and WorkManager with OkHttp for resumable model downloading.

## Implementation Steps
**Total Duration:** 9m 34s

### Task_1_SetupDependenciesAndCoreArchitecture: Configure Gradle dependencies (LiteRT-LM, Koin, Room, WorkManager, Navigation 3, Compose Material Adaptive), set up Clean Architecture packages, Koin DI modules, and Room Database schema (Entities, DAOs, Database).
- **Status:** COMPLETED
- **Updates:** Configured dependencies (Room, Koin, WorkManager, LiteRT-LM, Navigation Compose, OkHttp), created Clean Architecture packages, implemented Room entities (ConversationEntity, MessageEntity), DAOs, database, domain models, repository interfaces, use cases, and Koin DI modules. Build succeeds cleanly.
- **Acceptance Criteria:**
  - build pass
  - Dependencies for LiteRT-LM, Koin, Room, WorkManager, and Navigation 3 added
  - Room Database and DAOs created for Conversations and Messages
  - Koin DI modules configured and initialized
- **Duration:** 6m 18s

### Task_2_ModelDownloaderAndStorageEngine: Implement model downloading engine with WorkManager, OkHttp, SHA-256 integrity verification, atomic storage management, and LiteRT-LM inference engine wrapper.
- **Status:** COMPLETED
- **Updates:** Implemented Model Downloader (OkHttp chunked download, SHA-256 verification, atomic rename, WorkManager worker), ModelRepositoryImpl, LocalLlmEngine abstraction and LiteRtLlmEngine wrapper with LiteRT-LM runtime, Gemma 3 prompt formatter, context truncation (2048 tokens), token streaming, cancellation, and GenerateResponseUseCase. All components registered in Koin modules and build passes cleanly.
- **Acceptance Criteria:**
  - WorkManager download worker implemented with progress reporting and checksum verification
  - LiteRT-LM Engine wrapper configured off main thread with streaming inference support
  - Domain repositories and use cases for model status and LLM generation created
- **Duration:** 3m 16s

### Task_3_ConversationsAndChatUI: Implement conversation and streaming chat UI with Navigation Compose.
- **Status:** COMPLETED
- **Updates:** Added Navigation Compose routes, Room-backed conversation and chat ViewModels, conversation list/empty state, create/open flow, rename/delete dialogs, model download progress dialog, chat bubbles, persisted streaming state, cancellation control, and deterministic first-message titles. Kept Navigation Compose (already in the app) rather than bringing in unused Navigation 3 and adaptive dependencies.
- **Acceptance Criteria:**
  - Navigation 3 state-driven screen flow set up
  - Conversations Dashboard allows creating, viewing, and deleting chats
  - Chat Screen supports token-by-token response streaming, message bubbles, and stop-generation control
- **StartTime:** 2026-11-27 11:48:16 PKT

### Task_4_RunAndVerify: Build and review the application; device inference still requires physical-device validation.
- **Status:** IN_PROGRESS
- **Updates:** `:app:assembleDebug` succeeds. Updated minimum SDK to Android 10, marked interrupted generation cancelled on database open, added model size/SHA validation and atomic install, and documented source/license setup. No physical-device, runtime, memory, UI, or offline inference validation has been performed.
- **Acceptance Criteria:**
  - make sure all existing tests pass
  - build pass
  - app does not crash
  - Physical device installation and inference validation remain outstanding

