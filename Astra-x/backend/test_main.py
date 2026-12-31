from types import SimpleNamespace

from fastapi.testclient import TestClient

import main
from main import app

client = TestClient(app)


def test_health_reports_service_and_capabilities():
    response = client.get("/health")
    assert response.status_code == 200
    payload = response.json()
    assert payload["status"] == "ok"
    assert payload["service"] == "Astra x"
    assert payload["features"]["conversation_context"] is True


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

    class FakeResponses:
        def create(self, **kwargs):
            captured.update(kwargs)
            return SimpleNamespace(output_text="Hello from Astra.")

    fake_client = SimpleNamespace(responses=FakeResponses())
    monkeypatch.setattr(main, "get_client", lambda: fake_client)
    response = client.post("/v1/chat", json={
        "message": "What next?",
        "mode": "AI Brain",
        "history": [{"role": "user", "content": "Hi"}, {"role": "assistant", "content": "Hello"}],
    })
    assert response.status_code == 200
    assert response.json()["reply"] == "Hello from Astra."
    assert captured["input"][0] == {"role": "user", "content": "Hi"}
    assert captured["input"][-1]["role"] == "user"


def test_deep_research_enables_web_search(monkeypatch):
    captured = {}

    class FakeResponses:
        def create(self, **kwargs):
            captured.update(kwargs)
            return SimpleNamespace(output_text="Research summary.")

    monkeypatch.setattr(main, "get_client", lambda: SimpleNamespace(responses=FakeResponses()))
    response = client.post("/v1/chat", json={"message": "Research this", "mode": "Deep Research"})
    assert response.status_code == 200
    assert captured["tools"] == [{"type": "web_search_preview"}]


def test_image_endpoint_returns_generated_image(monkeypatch):
    fake_data = SimpleNamespace(b64_json="aGVsbG8=")
    fake_images = SimpleNamespace(generate=lambda **kwargs: SimpleNamespace(data=[fake_data]))
    monkeypatch.setattr(main, "get_client", lambda: SimpleNamespace(images=fake_images))
    response = client.post("/v1/images/generate", json={"prompt": "A simple blue square"})
    assert response.status_code == 200
    assert response.json()["image_base64"] == "aGVsbG8="


def test_api_rate_limit_returns_429(monkeypatch):
    monkeypatch.setattr(main, "_RATE_LIMIT", 1)
    monkeypatch.delenv("OPENAI_API_KEY", raising=False)
    main._requests.clear()
    first = client.post("/v1/chat", json={"message": "hello"})
    second = client.post("/v1/chat", json={"message": "hello"})
    assert first.status_code == 503
    assert second.status_code == 429
    main._requests.clear()
