# Astra x

Astra x is an Android chat client with a FastAPI backend. The backend uses open-weight models through Hugging Face Inference Providers. The Android app never contains the provider token.

## Features
- AI Brain, AI Coding, Deep Research, Image Studio, Video Analysis, 3D Studio and Voice Assistant modes.
- Chat and coding use a configurable Qwen instruction model.
- Video/image understanding uses a configurable Qwen vision-language model.
- Image generation uses FLUX.1 Schnell through Hugging Face Inference Providers.
- Deep Research uses web search results supplied to the model; sources may be incomplete and should be checked.
- Android speech-to-text and text-to-speech.
- Local chat history saved on-device (up to 80 messages; generated image bytes are not persisted).
- 3D Studio provides modelling guidance and Blender scripts; it does not currently create hosted 3D files.

## Deploy the backend
1. Create or use a Hugging Face account with Inference Providers access. Usage may be subject to provider pricing, credits, model availability and rate limits.
2. Create a Hugging Face access token with the required inference permissions. Keep it private; never paste it into chat, commit it, or put it in the APK. An adult account owner should manage any account, token and billing setup.
3. Create/update the Render service from this repository. Render reads the root `render.yaml`.
4. Add `HF_TOKEN` as a secret environment variable in the Render service. The model IDs are configured in `render.yaml` and can be changed there.
5. Wait for deployment and check the service `/health` endpoint. The default hostname is `https://astra-x-api.onrender.com`; use the actual hostname Render assigns if different.
6. In GitHub repository Settings → Secrets and variables → Actions, set `ASTRA_API_BASE_URL` to the full HTTPS backend URL ending in `/`.
7. Run the **Build Astra x APK** workflow on branch `astra-x`. Download the APK from the successful run or the `astra-x-latest` release.

## Model configuration
- `HF_CHAT_MODEL`: default `Qwen/Qwen2.5-72B-Instruct`
- `HF_VISION_MODEL`: default `Qwen/Qwen2.5-VL-7B-Instruct`
- `HF_IMAGE_MODEL`: default `black-forest-labs/FLUX.1-schnell`

Model availability and provider support can change. If a selected model is not served by an available provider, choose a currently supported model on Hugging Face and update the corresponding environment variable.

## Android build
The Gradle property `ASTRA_API_BASE_URL` configures the backend URL. For local emulator development:
```sh
gradle assembleDebug -PASTRA_API_BASE_URL=http://10.0.2.2:8000/
```
For a physical phone, use a publicly reachable HTTPS URL.

## Tests
From `Astra-x/backend`, install requirements and run `pytest -q`. Android CI runs `gradle assembleDebug`. A successful build does not replace testing on a physical phone.
