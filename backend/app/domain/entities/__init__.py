"""Domain entities – pure business objects independent of persistence."""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime
from typing import Optional
from uuid import UUID, uuid4


@dataclass
class StartupProfile:
    name: str
    founder: str
    product_description: str
    stage: str
    geography: str
    sectors: list[str] = field(default_factory=list)
    website: Optional[str] = None
    funding_amount: Optional[float] = None
    funding_currency: str = "USD"
    business_model: Optional[str] = None
    traction: Optional[str] = None
    team: Optional[str] = None
    competitors: Optional[str] = None
    id: UUID = field(default_factory=uuid4)


@dataclass
class InvestorProfile:
    name: str
    investor_type: str = "unknown"
    website: Optional[str] = None
    domain: Optional[str] = None
    description: Optional[str] = None
    investment_thesis: Optional[str] = None
    stages: list[str] = field(default_factory=list)
    sectors: list[str] = field(default_factory=list)
    geographies: list[str] = field(default_factory=list)
    public_email: Optional[str] = None
    source_urls: list[str] = field(default_factory=list)
    confidence_score: float = 0.0
    id: UUID = field(default_factory=uuid4)


@dataclass
class ExtractedFact:
    """A single crawled fact with provenance – never invent values."""

    field_name: str
    value: Optional[str]
    source_url: str
    confidence_score: float
    extracted_at: datetime
    evidence: Optional[str] = None

    @property
    def is_known(self) -> bool:
        return self.value is not None and str(self.value).strip() != ""


@dataclass
class MatchResult:
    startup_id: UUID
    investor_id: UUID
    score: float
    breakdown: dict
    reasoning: Optional[str] = None
    strengths: list[str] = field(default_factory=list)
    weaknesses: list[str] = field(default_factory=list)
    recommendations: list[str] = field(default_factory=list)
