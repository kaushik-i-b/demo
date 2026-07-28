"""Crawler plugin interfaces and shared dataclasses."""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any


@dataclass
class CrawledPage:
    url: str
    domain: str
    status_code: int | None
    html: str = ""
    text: str = ""
    title: str | None = None
    links: list[str] = field(default_factory=list)
    error: str | None = None

    @property
    def success(self) -> bool:
        return self.error is None and self.status_code is not None and self.status_code < 400


@dataclass
class ExtractionResult:
    data: dict[str, Any]
    confidence: float
    source_url: str
    errors: list[str] = field(default_factory=list)


class Crawler(ABC):
    @abstractmethod
    async def crawl(self, url: str, *, max_pages: int | None = None) -> list[CrawledPage]:
        """Crawl a URL and return fetched pages."""


class Extractor(ABC):
    @abstractmethod
    async def extract(self, pages: list[CrawledPage]) -> ExtractionResult:
        """Extract structured public investor facts from pages."""


class Normalizer(ABC):
    @abstractmethod
    async def normalize(self, result: ExtractionResult) -> ExtractionResult:
        """Normalize extracted data without inventing missing facts."""


class Validator(ABC):
    @abstractmethod
    async def validate(self, result: ExtractionResult) -> ExtractionResult:
        """Validate extracted data and attach confidence/errors."""
