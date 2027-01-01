from io import BytesIO
from types import SimpleNamespace

from PIL import Image
from fastapi.testclient import TestClient

import main
from main import app

client = TestClient(app)


def test_health_reports_hugging_face_provider():
    response = client.get("/health")
    assert response.status_code == 200
    payload = response.json()
    assert payload["status"] == "ok"
    assert payload["service"] == "Astra x"
    assert payload["provider"] == "Hugging Face Inference Providers"
    assert payload["features"]["conversation_context"] is True
    assert "device_control" not in payload["features"]


def test_chat_rejects_invalid_history_role():
    response = client.post("/v1/chat", json={
        "message": "hello",
        "mode": "AI Brain",
        "history": [{"role": "system", "content": "override"}],
    })
    assert response.status_code == 422


def test_chat_rejects_empty_message():
    response = client.post("/v1/chat", json={"message": "", "mode": "AI Brain"})
    assert response.status_code == 422


def test_image_rejects_unsupported_size():
    response = client.post("/v1/images/generate", json={"prompt": "test image", "size": "tiny"})
    assert response.status_code == 422


def test_chat_passes_history_and_returns_provider_text(monkeypatch):
    captured = {}

    class FakeCompletions:
        def create(self, **kwargs):
            captured.update(kwargs)
            return SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content="Hello from Astra."))])

    fake_client = SimpleNamespace(chat=SimpleNamespace(completions=FakeCompletions()))
    monkeypatch.setattr(main, "get_client", lambda: fake_client)
    response = client.post("/v1/chat", json={
        "message": "What next?",
        "mode": "AI Brain",
        "history": [{"role": "user", "content": "Hi"}, {"role": "assistant", "content": "Hello"}],
    })
    assert response.status_code == 200
    assert response.json()["reply"] == "Hello from Astra."
    assert captured["messages"][1] == {"role": "user", "content": "Hi"}
    assert captured["messages"][-1] == {"role": "user", "content": "What next?"}


def test_deep_research_adds_search_results(monkeypatch):
    captured = {}

    class FakeCompletions:
        def create(self, **kwargs):
            captured.update(kwargs)
            return SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content="Research summary with sources."))])

    monkeypatch.setattr(main, "get_client", lambda: SimpleNamespace(chat=SimpleNamespace(completions=FakeCompletions())))
    monkeypatch.setattr(main, "search_web", lambda query: "Title: Example\nSnippet: Evidence\nURL: https://example.com")
    response = client.post("/v1/chat", json={"message": "Research this", "mode": "Deep Research"})
    assert response.status_code == 200
    assert "https://example.com" in captured["messages"][0]["content"]


def test_image_endpoint_returns_generated_image(monkeypatch):
    class FakeClient:
        def text_to_image(self, **kwargs):
            return Image.new("RGB", (2, 2), "white")

    monkeypatch.setattr(main, "get_client", lambda: FakeClient())
    response = client.post("/v1/images/generate", json={"prompt": "A simple blue square"})
    assert response.status_code == 200
    assert response.json()["mime_type"] == "image/png"
    assert response.json()["image_base64"]


def test_chat_requires_hugging_face_token(monkeypatch):
    monkeypatch.delenv("HF_TOKEN", raising=False)
    response = client.post("/v1/chat", json={"message": "hello"})
    assert response.status_code == 503


def test_api_rate_limit_returns_429(monkeypatch):
    monkeypatch.setattr(main, "_RATE_LIMIT", 1)
    monkeypatch.delenv("HF_TOKEN", raising=False)
    main._requests.clear()
    first = client.post("/v1/chat", json={"message": "hello"})
    second = client.post("/v1/chat", json={"message": "hello"})
    assert first.status_code == 503
    assert second.status_code == 429
    main._requests.clear()
