"""Unit tests for natural-language search tokenization."""

from app.infrastructure.repositories.search_repo import tokenize_query


def test_tokenize_strips_investor_stopwords():
    assert "india" in tokenize_query("investors in india")
    assert "investor" not in tokenize_query("investors in india")
    assert "in" not in tokenize_query("investors in india")


def test_tokenize_expands_india_aliases():
    tokens = tokenize_query("investors in india")
    assert "india" in tokens
    assert "indian" in tokens
    assert "asia" not in tokens


def test_tokenize_keeps_sector_terms():
    tokens = tokenize_query("AI SaaS seed Europe")
    assert "ai" in tokens
    assert "saas" in tokens
    assert "europe" in tokens
