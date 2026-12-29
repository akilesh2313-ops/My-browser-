import os
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from openai import OpenAI

app = FastAPI(title="Astra x API", version="1.0.0")

# Development-friendly CORS. Restrict allow_origins to your app/web domain for production.
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=False,
    allow_methods=["GET", "POST"],
    allow_headers=["Content-Type", "Authorization"],
)

MODEL = os.getenv("OPENAI_MODEL", "gpt-4.1-mini")

class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=12000)
    mode: str = Field(default="AI Brain", max_length=64)

class ChatResponse(BaseModel):
    reply: str

MODE_GUIDANCE = {
    "AI Brain": "Be a helpful, accurate general-purpose assistant. Explain reasoning clearly without exposing hidden chain-of-thought.",
    "AI Coding": "Act as a careful software engineering assistant. Provide correct, secure, maintainable code and explain how to run it.",
    "Deep Research": "Help structure research carefully. Distinguish established facts from uncertainty and do not invent citations.",
    "Image Studio": "Help the user develop image concepts and prompts. If image generation is not connected, be transparent.",
    "Video Analysis": "Help plan video analysis. Do not claim to have seen a video unless one is actually supplied to a connected service.",
    "3D Studio": "Help with 3D modelling concepts, geometry, workflows, and scripts. Be clear about what is conceptual.",
    "Voice Assistant": "Respond conversationally and concisely, suitable for spoken playback.",
}

@app.get("/health")
def health():
    return {"status": "ok", "service": "Astra x"}

@app.post("/v1/chat", response_model=ChatResponse)
def chat(body: ChatRequest):
    api_key = os.getenv("OPENAI_API_KEY")
    if not api_key:
        raise HTTPException(status_code=503, detail="Server is missing OPENAI_API_KEY.")
    try:
        client = OpenAI(api_key=api_key)
        instruction = MODE_GUIDANCE.get(body.mode, MODE_GUIDANCE["AI Brain"])
        response = client.responses.create(
            model=MODEL,
            instructions=(
                "You are Astra x, an AI assistant. " + instruction +
                " Be honest about limitations. Do not claim unavailable tools were used."
            ),
            input=body.message,
        )
        return ChatResponse(reply=response.output_text)
    except Exception as exc:
        # Do not expose provider internals or secrets to clients.
        raise HTTPException(status_code=502, detail="The AI provider request failed.") from exc
