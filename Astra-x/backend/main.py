import os
from typing import List

from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from openai import OpenAI
from pydantic import BaseModel, Field

app = FastAPI(title="Astra x API", version="1.3.0")
origins = [x.strip() for x in os.getenv("ASTRA_ALLOWED_ORIGINS", "*").split(",") if x.strip()]
app.add_middleware(
    CORSMiddleware,
    allow_origins=origins,
    allow_credentials=False,
    allow_methods=["GET", "POST"],
    allow_headers=["Content-Type", "Authorization"],
)

MODEL = os.getenv("OPENAI_MODEL", "gpt-4.1-mini")
IMAGE_MODEL = os.getenv("OPENAI_IMAGE_MODEL", "gpt-image-1")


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
    "AI Brain": "Be a helpful, accurate general-purpose assistant. Follow conversation context, answer follow-up questions directly, and explain clearly.",
    "AI Coding": "Act as a careful software engineering assistant. Provide secure, maintainable code and explain how to run it.",
    "Deep Research": "Research the user's question using the web search tool. Prefer authoritative sources, compare evidence, cite sources in the answer, and clearly separate facts from uncertainty.",
    "Image Studio": "Help the user plan image concepts and prompts. Image generation is available through the dedicated image endpoint.",
    "Video Analysis": "Analyze only the supplied sampled video frames. State that conclusions are based on the provided frames, not continuous playback.",
    "3D Studio": "Help with 3D modelling, geometry, asset planning, and scripts. Do not claim a 3D file was generated unless a configured provider returned one.",
    "Voice Assistant": "Respond conversationally and concisely, suitable for spoken playback.",
    "Device Control": "Help the user operate Android using supported, user-authorized actions. Never claim an action was performed unless the Android app confirms it. Ask before sensitive actions and explain when Android requires a permission.",
}


def get_client():
    key = os.getenv("OPENAI_API_KEY")
    if not key:
        raise HTTPException(status_code=503, detail="Server is missing OPENAI_API_KEY.")
    return OpenAI(api_key=key)


@app.get("/health")
def health():
    return {"status": "ok", "service": "Astra x", "features": {
        "chat": True, "conversation_context": True, "deep_research": True,
        "image_generation": True, "video_frame_analysis": True,
        "voice": "android-device", "device_control": "permission-gated Android actions",
        "three_d_generation": bool(os.getenv("THREE_D_PROVIDER_URL")),
    }}


@app.post("/v1/chat", response_model=ChatResponse)
def chat(body: ChatRequest):
    try:
        client = get_client()
        instruction = MODE_GUIDANCE.get(body.mode, MODE_GUIDANCE["AI Brain"])
        conversation = [
            {"role": turn.role, "content": turn.content}
            for turn in body.history[-20:]
        ]
        content = [{"type": "input_text", "text": body.message}]
        for frame in body.images:
            if not frame.startswith("data:image/"):
                raise HTTPException(status_code=400, detail="Images must be image data URLs.")
            content.append({"type": "input_image", "image_url": frame})
        conversation.append({"role": "user", "content": content})
        kwargs = {}
        if body.mode == "Deep Research":
            kwargs["tools"] = [{"type": "web_search_preview"}]
        response = client.responses.create(
            model=MODEL,
            instructions="You are Astra x. " + instruction + " Be honest about limitations.",
            input=conversation,
            **kwargs,
        )
        return ChatResponse(reply=response.output_text)
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=502, detail="The AI provider request failed.") from exc


@app.post("/v1/images/generate", response_model=ImageResponse)
def generate_image(body: ImageRequest):
    try:
        result = get_client().images.generate(
            model=IMAGE_MODEL, prompt=body.prompt, size=body.size
        )
        encoded = result.data[0].b64_json
        if not encoded:
            raise HTTPException(status_code=502, detail="Image provider returned no image.")
        return ImageResponse(image_base64=encoded)
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=502, detail="Image generation failed. Check server model access and billing.") from exc
