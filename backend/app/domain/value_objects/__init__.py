"""Domain value objects."""

from __future__ import annotations

from dataclasses import dataclass
import re


@dataclass(frozen=True)
class EmailAddress:
    value: str

    def __post_init__(self) -> None:
        if not re.match(r"^[^@\s]+@[^@\s]+\.[^@\s]+$", self.value):
            raise ValueError(f"Invalid email: {self.value}")

    def __str__(self) -> str:
        return self.value


@dataclass(frozen=True)
class DomainName:
    value: str

    def __post_init__(self) -> None:
        cleaned = self.value.lower().strip().removeprefix("www.")
        object.__setattr__(self, "value", cleaned)
        if not cleaned or " " in cleaned or "." not in cleaned:
            raise ValueError(f"Invalid domain: {self.value}")

    def __str__(self) -> str:
        return self.value


@dataclass(frozen=True)
class Confidence:
    score: float

    def __post_init__(self) -> None:
        if not 0.0 <= self.score <= 1.0:
            raise ValueError("Confidence must be between 0 and 1")

    @property
    def label(self) -> str:
        if self.score >= 0.8:
            return "high"
        if self.score >= 0.5:
            return "medium"
        if self.score > 0:
            return "low"
        return "unknown"


@dataclass(frozen=True)
class MatchWeights:
    sector: float = 25.0
    stage: float = 20.0
    country: float = 15.0
    business_model: float = 10.0
    portfolio_similarity: float = 15.0
    thesis: float = 10.0
    recent: float = 5.0

    def __post_init__(self) -> None:
        total = (
            self.sector
            + self.stage
            + self.country
            + self.business_model
            + self.portfolio_similarity
            + self.thesis
            + self.recent
        )
        if abs(total - 100.0) > 0.01:
            raise ValueError(f"Match weights must sum to 100, got {total}")

    def as_dict(self) -> dict[str, float]:
        return {
            "sector": self.sector,
            "stage": self.stage,
            "country": self.country,
            "business_model": self.business_model,
            "portfolio_similarity": self.portfolio_similarity,
            "thesis": self.thesis,
            "recent": self.recent,
        }


PIPELINE_STATUSES = (
    "prospect",
    "research",
    "contacted",
    "meeting_scheduled",
    "due_diligence",
    "rejected",
    "invested",
)

OUTREACH_TYPES = (
    "cold_email",
    "warm_intro",
    "linkedin",
    "follow_up",
    "thank_you",
)
