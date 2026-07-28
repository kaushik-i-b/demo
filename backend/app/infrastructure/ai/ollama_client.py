"""Ollama client for local LLM chat and embeddings.

Never calls paid APIs. All inference goes through a self-hosted Ollama instance.
"""

from __future__ import annotations

import json
from typing import Any, Optional

import httpx
from tenacity import (
    retry,
    retry_if_exception_type,
    stop_after_attempt,
    wait_exponential,
)

from app.core.config import get_settings
from app.core.exceptions import AIServiceError
from app.core.logging import get_logger

logger = get_logger(__name__)


class OllamaClient:
    """Thin async client around the Ollama HTTP API."""

    def __init__(
        self,
        base_url: Optional[str] = None,
        chat_model: Optional[str] = None,
        embed_model: Optional[str] = None,
        timeout: Optional[int] = None,
    ) -> None:
        settings = get_settings()
        self.base_url = (base_url or settings.ollama_base_url).rstrip("/")
        self.chat_model = chat_model or settings.ollama_chat_model
        self.embed_model = embed_model or settings.ollama_embed_model
        self.timeout = timeout or settings.ollama_timeout
        self.embed_dimensions = settings.embedding_dimensions

    def _client(self) -> httpx.AsyncClient:
        return httpx.AsyncClient(base_url=self.base_url, timeout=self.timeout)

    async def health(self) -> bool:
        try:
            async with self._client() as client:
                resp = await client.get("/api/tags")
                return resp.status_code == 200
        except Exception:
            return False

    async def chat(
        self,
        prompt: str,
        system: Optional[str] = None,
        temperature: float = 0.2,
        format_json: bool = False,
        fallback: str | None = None,
    ) -> str:
        messages: list[dict[str, str]] = []
        if system:
            messages.append({"role": "system", "content": system})
        messages.append({"role": "user", "content": prompt})

        payload: dict[str, Any] = {
            "model": self.chat_model,
            "messages": messages,
            "stream": False,
            "options": {"temperature": temperature},
        }
        if format_json:
            payload["format"] = "json"

        try:
            return await self._chat_with_retry(payload)
        except Exception as exc:
            logger.warning("ollama_chat_fallback", error=str(exc))
            if fallback is not None:
                return fallback
            raise AIServiceError(f"Ollama chat failed: {exc}") from exc

    @retry(
        retry=retry_if_exception_type((httpx.HTTPError, AIServiceError)),
        stop=stop_after_attempt(3),
        wait=wait_exponential(multiplier=1, min=1, max=8),
        reraise=True,
    )
    async def _chat_with_retry(self, payload: dict[str, Any]) -> str:
        async with self._client() as client:
            resp = await client.post("/api/chat", json=payload)
            resp.raise_for_status()
            data = resp.json()
            content = data.get("message", {}).get("content", "")
            if not content:
                raise AIServiceError("Empty response from Ollama")
            return content.strip()

    async def chat_json(
        self,
        prompt: str,
        system: Optional[str] = None,
        temperature: float = 0.1,
        fallback: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        raw = await self.chat(
            prompt,
            system=system,
            temperature=temperature,
            format_json=True,
            fallback=json.dumps(fallback) if fallback is not None else None,
        )
        try:
            return json.loads(raw)
        except json.JSONDecodeError:
            # Attempt to extract JSON object from surrounding text
            start = raw.find("{")
            end = raw.rfind("}")
            if start >= 0 and end > start:
                try:
                    return json.loads(raw[start : end + 1])
                except json.JSONDecodeError:
                    pass
            logger.warning("ollama_json_parse_failed", raw=raw[:500])
            return fallback or {"raw": raw, "parse_error": True}

    async def chat_json_safe(
        self,
        prompt: str,
        system: Optional[str] = None,
        temperature: float = 0.1,
        fallback: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        """Chat JSON helper that never raises for Ollama availability issues."""
        try:
            return await self.chat_json(
                prompt,
                system=system,
                temperature=temperature,
                fallback=fallback,
            )
        except Exception as exc:
            logger.warning("ollama_chat_json_safe_fallback", error=str(exc))
            return fallback or {"available": False, "error": "ollama_unavailable"}

    async def embed(self, text: str) -> list[float]:
        if not text or not text.strip():
            return [0.0] * self.embed_dimensions
        try:
            embedding = await self._embed_with_retry(text.strip())
            if len(embedding) != self.embed_dimensions:
                logger.warning(
                    "ollama_embedding_dimension_mismatch",
                    expected=self.embed_dimensions,
                    actual=len(embedding),
                )
            return embedding
        except Exception as exc:
            logger.warning("ollama_embed_fallback", error=str(exc))
            return [0.0] * self.embed_dimensions

    @retry(
        retry=retry_if_exception_type((httpx.HTTPError, AIServiceError)),
        stop=stop_after_attempt(3),
        wait=wait_exponential(multiplier=1, min=1, max=8),
        reraise=True,
    )
    async def _embed_with_retry(self, text: str) -> list[float]:
        async with self._client() as client:
            resp = await client.post(
                "/api/embeddings",
                json={"model": self.embed_model, "prompt": text},
            )
            resp.raise_for_status()
            data = resp.json()
            embedding = data.get("embedding")
            if not embedding:
                raise AIServiceError("Empty embedding from Ollama")
            return list(embedding)

    async def embed_safe(self, text: str) -> Optional[list[float]]:
        """Embed with graceful None fallback when Ollama is unavailable."""
        if not text or not text.strip():
            return None
        try:
            embedding = await self._embed_with_retry(text.strip())
            if not embedding:
                return None
            return list(embedding)
        except Exception as exc:
            logger.warning("embed_safe_fallback", error=str(exc))
            return None


_ollama_client: Optional[OllamaClient] = None


def get_ollama_client() -> OllamaClient:
    global _ollama_client
    if _ollama_client is None:
        _ollama_client = OllamaClient()
    return _ollama_client
