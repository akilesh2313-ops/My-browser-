# Astra x

Astra x is an Android chat client with a FastAPI backend. The Android app never contains the OpenAI provider key.

## Features
- AI Brain, AI Coding, Deep Research, Image Studio, Video Analysis, 3D Studio and Voice Assistant modes.
- Android speech-to-text and text-to-speech.
- Local chat history saved on-device (up to 80 messages; generated image bytes are not persisted).
- Deep Research uses the OpenAI Responses API web-search tool.
- Image generation uses the configured OpenAI image model.
- Device Control supports four explicit, allowlisted Android navigation actions after the user enables the Accessibility service.

## Deploy the backend
1. Create a new Blueprint in Render using this repository. Render reads the root `render.yaml`.
2. Set `OPENAI_API_KEY` in the Render service environment. Never commit this key or put it in the APK.
3. Wait for deployment and check the service `/health` endpoint. The default service hostname is `https://astra-x-api.onrender.com`; use the actual hostname Render assigns if different.
4. In GitHub repository Settings → Secrets and variables → Actions, add the repository secret `ASTRA_API_BASE_URL` with the full HTTPS base URL ending in `/`.
5. Run the **Build Astra x APK** workflow on branch `astra-x`. Download the APK from the successful run or the `astra-x-latest` release.

Provider access and billing are required for model-backed chat and image generation. The included in-memory rate limit is per process; use shared storage or hosting-level protection for multiple replicas.

## Android build
The Gradle property `ASTRA_API_BASE_URL` configures the backend URL. For local emulator development:
```sh
gradle assembleDebug -PASTRA_API_BASE_URL=http://10.0.2.2:8000/
```
For a physical phone, use a publicly reachable HTTPS URL.

## Device controls
Choose **Device Control**, tap **Enable device controls**, and enable Astra x in Android Accessibility settings. Supported exact commands:
- `go back`
- `go home`
- `show notifications`
- `open quick settings`

The service does not read screen content or perform arbitrary taps, purchases, messages, or settings changes. Android permission can be disabled at any time.

## Tests
From `Astra-x/backend`, install requirements and run `pytest -q`. Android CI runs `gradle assembleDebug`. A successful build does not replace testing on a physical phone.
