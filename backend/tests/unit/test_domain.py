"""Unit tests for domain value objects."""

import pytest

from app.domain.value_objects import (
    Confidence,
    DomainName,
    EmailAddress,
    MatchWeights,
    OUTREACH_TYPES,
    PIPELINE_STATUSES,
)


def test_email_address_valid():
    assert str(EmailAddress("founder@example.com")) == "founder@example.com"


def test_email_address_invalid():
    with pytest.raises(ValueError):
        EmailAddress("not-an-email")


def test_domain_name_strips_www():
    assert DomainName("www.Example.COM").value == "example.com"


def test_domain_name_invalid():
    with pytest.raises(ValueError):
        DomainName("nodot")


def test_confidence_labels():
    assert Confidence(0.9).label == "high"
    assert Confidence(0.6).label == "medium"
    assert Confidence(0.2).label == "low"
    assert Confidence(0.0).label == "unknown"


def test_match_weights_sum_to_100():
    weights = MatchWeights()
    assert abs(sum(weights.as_dict().values()) - 100.0) < 0.01


def test_pipeline_and_outreach_constants():
    assert "prospect" in PIPELINE_STATUSES
    assert "invested" in PIPELINE_STATUSES
    assert "cold_email" in OUTREACH_TYPES
    assert "thank_you" in OUTREACH_TYPES
