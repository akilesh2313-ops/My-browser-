from fastapi.testclient import TestClient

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
