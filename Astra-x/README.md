# Astra x — Full-stack Android AI starter

This project includes an Android client and a secure backend starter.

## Included
- Android chat UI with conversation history in memory
- Tool modes: AI Brain, AI Coding, Deep Research, Image Studio, Video Analysis, 3D Studio, Voice Assistant
- Android speech-to-text input and text-to-speech readout
- Backend API endpoint for model-backed chat
- Server-side API key configuration using environment variables
- Backend integration notes for image/video/3D providers

## Run the backend
1. Install Python 3.10+.
2. `cd backend`
3. Create a virtual environment and activate it.
4. `pip install -r requirements.txt`
5. Set `OPENAI_API_KEY` in the server environment.
6. Optional: set `OPENAI_MODEL` to a model available to your API account.
7. Run: `uvicorn main:app --host 0.0.0.0 --port 8000`

For local Android emulator testing, the app uses `http://10.0.2.2:8000/`. For a physical phone or production, change `BASE_URL` in `Api.kt` to your HTTPS backend URL. Never use a plain HTTP public endpoint.

## Run Android
1. Open the `android` folder in Android Studio.
2. Let Gradle sync.
3. Run the `app` configuration on an emulator or Android device.
4. Start the backend first.

## Security
- Keep API keys on the backend only.
- Add user authentication, rate limiting, abuse protection, logging minimisation, and privacy/retention controls before public release.
- Do not publish a backend with unrestricted access.
- The app's backend URL is a development default, not a production endpoint.

## Capability status
Chat is wired to the backend. Voice input/output uses Android system speech services. Image generation, video understanding, and 3D generation have UI modes and backend extension points; they require separate provider integrations and are not falsely represented as active by this starter.
