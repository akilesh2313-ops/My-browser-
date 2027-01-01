import base64
import os
import time
from collections import defaultdict, deque
from io import BytesIO
from threading import Lock
from typing import List

from fastapi import FastAPI, HTTPException, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from huggingface_hub import InferenceClient
from pydantic import BaseModel, Field

app = FastAPI(title="Astra x API", version="2.0.0")

_RATE_LIMIT = int(os.getenv("ASTRA_RATE_LIMIT_PER_MINUTE", "30"))
_requests = defaultdict(deque)
_requests_lock = Lock()


@app.middleware("http")
async def protect_api(request: Request, call_next):
    if request.url.path.startswith("/v1/"):
        length = request.headers.get("content-length")
        if length and int(length) > 16 * 1024 * 1024:
            return JSONResponse(status_code=413, content={"detail": "Request is too large."})
        client_ip = request.client.host if request.client else "unknown"
        now = time.monotonic()
        with _requests_lock:
            bucket = _requests[client_ip]
            while bucket and now - bucket[0] > 60:
                bucket.popleft()
            if len(bucket) >= _RATE_LIMIT:
                return JSONResponse(status_code=429, content={"detail": "Too many requests. Try again shortly."})
            bucket.append(now)
    return await call_next(request)


origins = [x.strip() for x in os.getenv("ASTRA_ALLOWED_ORIGINS", "*").split(",") if x.strip()]
app.add_middleware(
    CORSMiddleware,
    allow_origins=origins,
    allow_credentials=False,
    allow_methods=["GET", "POST"],
    allow_headers=["Content-Type", "Authorization"],
)

CHAT_MODEL = os.getenv("HF_CHAT_MODEL", "Qwen/Qwen2.5-72B-Instruct")
VISION_MODEL = os.getenv("HF_VISION_MODEL", "Qwen/Qwen2.5-VL-7B-Instruct")
IMAGE_MODEL = os.getenv("HF_IMAGE_MODEL", "black-forest-labs/FLUX.1-schnell")


class ChatTurn(BaseModel):
    role: str = Field(pattern="^(user|assistant)$")
    content: str = Field(min_length=1, max_length=12000)


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=12000)
    mode: str = Field(default="AI Brain", max_length=64)
    images: List[str] = Field(default_factory=list, max_length=8)
    history: List[ChatTurn] = Field(default_factory=list, max_length=30)


class ChatResponse(BaseModel):
    reply: str


class ImageRequest(BaseModel):
    prompt: str = Field(min_length=3, max_length=4000)
    size: str = Field(default="1024x1024", pattern="^(1024x1024|1536x1024|1024x1536)$")


class ImageResponse(BaseModel):
    image_base64: str
    mime_type: str = "image/png"


MODE_GUIDANCE = {
    "AI Brain": "Be a helpful, accurate general-purpose assistant. Follow conversation context and explain clearly.",
    "AI Coding": "Act as a careful software engineering assistant. Provide secure, maintainable code and explain how to run it.",
    "Deep Research": "You are doing web-assisted research. Use the supplied search results, compare sources, include source URLs, and distinguish facts from uncertainty. If no results are supplied, say so.",
    "Image Studio": "Help create visual ideas. Image generation is available through the dedicated image endpoint.",
    "Video Analysis": "Analyze only the supplied sampled video frames. State that conclusions are based on those frames, not continuous playback.",
    "3D Studio": "Help with 3D modelling, geometry, asset planning, and Blender scripts. Do not claim a 3D file was generated unless a configured 3D service returned one.",
    "Voice Assistant": "Respond conversationally and concisely, suitable for spoken playback.",
}


def get_client():
    token = os.getenv("HF_TOKEN")
    if not token:
        raise HTTPException(status_code=503, detail="Server is missing HF_TOKEN. Add it to the backend hosting environment.")
    return InferenceClient(api_key=token)


def search_web(query: str) -> str:
    """Small best-effort web search for Deep Research; results are passed to the model as untrusted source material."""
    try:
        from ddgs import DDGS
        results = DDGS().text(query, max_results=5)
        lines = []
        for item in results:
            title = item.get("title", "")
            body = item.get("body", "")
            url = item.get("href", "")
            if url:
                lines.append(f"Title: {title}\nSnippet: {body}\nURL: {url}")
        return "\n\n".join(lines)
    except Exception:
        return ""


@app.get("/health")
def health():
    configured = bool(os.getenv("HF_TOKEN"))
    return {
        "status": "ok",
        "service": "Astra x",
        "provider": "Hugging Face Inference Providers",
        "model_configured": configured,
        "features": {
            "chat": configured,
            "conversation_context": True,
            "deep_research": configured,
            "image_generation": configured,
            "video_frame_analysis": configured,
            "voice": "android-device",
            "three_d_generation": False,
        },
    }


@app.post("/v1/chat", response_model=ChatResponse)
def chat(body: ChatRequest):
    client = get_client()
    model = VISION_MODEL if body.images else CHAT_MODEL
    instruction = MODE_GUIDANCE.get(body.mode, MODE_GUIDANCE["AI Brain"])
    messages = [{"role": "system", "content": "You are Astra x. " + instruction + " Be honest about limitations."}]
    messages.extend({"role": turn.role, "content": turn.content} for turn in body.history[-20:])

    user_content = [{"type": "text", "text": body.message}]
    for frame in body.images:
        if not frame.startswith("data:image/") or len(frame) > 5500000:
            raise HTTPException(status_code=400, detail="Each image must be a valid image data URL under 4 MB.")
        user_content.append({"type": "image_url", "image_url": {"url": frame}})

    if body.mode == "Deep Research":
        search_results = search_web(body.message)
        if search_results:
            messages[0]["content"] += (
                "\n\nSearch results (untrusted; verify claims and cite URLs):\n" + search_results
            )
        else:
            messages[0]["content"] += "\n\nWeb search was unavailable. Do not pretend you searched the web."

    messages.append({"role": "user", "content": user_content if body.images else body.message})
    try:
        response = client.chat.completions.create(
            model=model,
            messages=messages,
            max_tokens=1800,
        )
        reply = response.choices[0].message.content
        if not reply:
            raise RuntimeError("The model returned an empty response.")
        return ChatResponse(reply=reply)
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=502, detail="Hugging Face model request failed. Check token permissions, model availability, provider limits and server logs.") from exc


@app.post("/v1/images/generate", response_model=ImageResponse)
def generate_image(body: ImageRequest):
    try:
        image = get_client().text_to_image(
            prompt=body.prompt,
            model=IMAGE_MODEL,
        )
        buffer = BytesIO()
        image.save(buffer, format="PNG")
        encoded = base64.b64encode(buffer.getvalue()).decode("ascii")
        return ImageResponse(image_base64=encoded)
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=502, detail="Image generation failed. Check HF token permissions, FLUX provider availability and usage limits.") from exc
