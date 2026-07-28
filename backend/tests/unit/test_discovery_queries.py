"""Tests for discovery query generation without a live Ollama service."""

from __future__ import annotations

from app.application.services.discovery_service import DiscoveryService


class EmptyOllama:
    async def chat_json_safe(self, *args, fallback=None, **kwargs):
        return {}


class FallbackOllama:
    async def chat_json_safe(self, *args, fallback=None, **kwargs):
        return fallback


def _service_with(ollama):
    service = object.__new__(DiscoveryService)
    service.ollama = ollama
    return service


async def test_generate_queries_uses_rules_fallback_without_ollama(sample_startup):
    queries = await DiscoveryService.generate_queries(
        _service_with(FallbackOllama()),
        sample_startup,
    )

    assert queries
    assert len(queries) <= 12
    assert "United States ai seed venture capital investors" in queries
    assert "fintech angel investors United States" in queries


async def test_generate_queries_falls_back_when_model_response_has_no_queries(sample_startup):
    queries = await DiscoveryService.generate_queries(
        _service_with(EmptyOllama()),
        sample_startup,
    )

    assert queries == DiscoveryService._rules_queries(sample_startup)


async def test_generate_queries_filters_blank_and_non_string_model_items(sample_startup):
    class MixedOllama:
        async def chat_json_safe(self, *args, fallback=None, **kwargs):
            return {"queries": ["  climate vc  ", "", None, 42, "seed investors"]}

    queries = await DiscoveryService.generate_queries(
        _service_with(MixedOllama()),
        sample_startup,
    )

    assert queries == ["climate vc", "seed investors"]


def test_normalized_domain_handles_urls_and_invalid_values():
    assert DiscoveryService.normalized_domain("https://www.ExampleVC.com/about") == "examplevc.com"
    assert DiscoveryService.normalized_domain("subdomain.fund.co.uk/path") == "fund.co.uk"
    assert DiscoveryService.normalized_domain(None) is None
    assert DiscoveryService.normalized_domain("localhost") is None
