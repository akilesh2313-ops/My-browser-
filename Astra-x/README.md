# Astra x — Android AI app and API

## Features implemented in this branch
- Android chat interface with AI Brain, AI Coding, Deep Research, Image Studio, Video Analysis, 3D Studio and Voice Assistant modes.
- Speech-to-text and text-to-speech through Android device services.
- FastAPI backend for model-backed chat.
- Deep Research mode uses the OpenAI Responses API web-search tool.
- Image generation endpoint at `POST /v1/images/generate` (requires image-model access and API billing).
- Video Analysis backend accepts up to eight sampled image frames at `POST /v1/chat` with mode `Video Analysis`; it analyzes those frames, not an entire video stream.
- Health endpoint reports configured capabilities.

## Run the backend
1. Install Python 3.10+.
2. `cd backend`
3. `pip install -r requirements.txt`
4. Set `OPENAI_API_KEY` in the server environment.
5. Optional: set `OPENAI_MODEL` and `OPENAI_IMAGE_MODEL`.
6. Run: `uvicorn main:app --host 0.0.0.0 --port 8000`.

Never put provider keys in the APK or GitHub. Use a secret manager/environment variables on your deployed backend.

## Android build
Open `android` in Android Studio, sync Gradle, and run the app. The default `BASE_URL` is emulator-only. For a physical phone, set it to your deployed HTTPS backend URL.

## Important capability notes
- Voice features use Android speech services.
- Video analysis requires a client to sample frames and send them as image data URLs; this branch's backend does not decode arbitrary video files.
- 3D Studio currently provides AI-assisted modelling guidance only. A 3D generation provider must be selected, configured, and tested before downloadable 3D assets can be offered.
- Chat history is currently in-memory and is lost when the app process is cleared. Persistent local history is a next implementation step.
- Before public release add authentication, rate limiting, request-size limits, privacy/retention controls, and restrictive CORS settings. Do not expose an unrestricted backend.
