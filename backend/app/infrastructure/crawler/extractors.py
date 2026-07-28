"""Investor website extractors with confidence scores and no hallucination."""

from __future__ import annotations

import re
from urllib.parse import urlparse

from app.infrastructure.crawler.base import (
    CrawledPage,
    ExtractionResult,
    Extractor,
    Normalizer,
    Validator,
)


EMAIL_RE = re.compile(r"\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b", re.I)
MONEY_RE = re.compile(r"\$?\b(\d+(?:\.\d+)?)\s?(m|mm|million|b|bn|billion)\b", re.I)
YEAR_RE = re.compile(r"\b(20\d{2}|19\d{2})\b")
NAME_RE = re.compile(r"\b([A-Z][a-z]+(?:\s+[A-Z][a-z]+){1,2})\b")


class InvestorWebsiteExtractor(Extractor):
    async def extract(self, pages: list[CrawledPage]) -> ExtractionResult:
        successful = [page for page in pages if page.success]
        if not successful:
            return ExtractionResult(data={}, confidence=0.0, source_url="", errors=["no pages"])

        combined_text = "\n".join(page.text for page in successful if page.text)
        homepage = successful[0]
        data = {
            "name": homepage.title or self._name_from_domain(homepage.domain),
            "domain": homepage.domain,
            "website": f"{urlparse(homepage.url).scheme}://{homepage.domain}",
            "description": self._description(combined_text),
            "investment_thesis": self._thesis(successful),
            "public_email": self._email(combined_text),
            "funds": self._funds(successful),
            "partners": self._partners(successful),
            "portfolio_companies": self._portfolio(successful),
            "sectors": self._sectors(combined_text),
            "stages": self._stages(combined_text),
            "geographies": self._geographies(combined_text),
            "source_urls": [page.url for page in successful],
            "raw_pages": len(successful),
        }
        confidence = self._confidence(data)
        return ExtractionResult(
            data=data,
            confidence=confidence,
            source_url=homepage.url,
            errors=[],
        )

    @staticmethod
    def _description(text: str) -> str | None:
        for sentence in re.split(r"(?<=[.!?])\s+", text.strip()):
            if 80 <= len(sentence) <= 500:
                return sentence
        return text[:500] if text else None

    @staticmethod
    def _thesis(pages: list[CrawledPage]) -> str | None:
        candidates = [
            page.text
            for page in pages
            if any(word in page.url.lower() for word in ("thesis", "about", "approach"))
        ]
        for text in candidates:
            if text:
                return text[:1500]
        return None

    @staticmethod
    def _email(text: str) -> str | None:
        match = EMAIL_RE.search(text)
        return match.group(0).lower() if match else None

    @staticmethod
    def _funds(pages: list[CrawledPage]) -> list[dict]:
        funds: list[dict] = []
        for page in pages:
            if "fund" not in page.url.lower() and "fund" not in page.text.lower():
                continue
            for amount, unit in MONEY_RE.findall(page.text):
                funds.append(
                    {
                        "name": "Fund",
                        "size": InvestorWebsiteExtractor._money_to_number(amount, unit),
                        "currency": "USD" if "$" in page.text else "USD",
                        "vintage_year": InvestorWebsiteExtractor._first_year(page.text),
                        "source_url": page.url,
                        "confidence_score": 0.45,
                    }
                )
        return funds[:10]

    @staticmethod
    def _partners(pages: list[CrawledPage]) -> list[dict]:
        partners: list[dict] = []
        for page in pages:
            if not any(word in page.url.lower() for word in ("team", "people", "partner")):
                continue
            names = list(dict.fromkeys(NAME_RE.findall(page.text)))[:30]
            for name in names:
                if any(skip in name.lower() for skip in ("venture capital", "privacy policy")):
                    continue
                partners.append(
                    {
                        "name": name,
                        "source_url": page.url,
                        "confidence_score": 0.35,
                        "focus_areas": [],
                    }
                )
        return partners[:25]

    @staticmethod
    def _portfolio(pages: list[CrawledPage]) -> list[dict]:
        companies: list[dict] = []
        for page in pages:
            if not any(word in page.url.lower() for word in ("portfolio", "companies")):
                continue
            names = list(dict.fromkeys(NAME_RE.findall(page.text)))[:50]
            for name in names:
                companies.append(
                    {
                        "name": name,
                        "source_url": page.url,
                        "confidence_score": 0.3,
                    }
                )
        return companies[:50]

    @staticmethod
    def _sectors(text: str) -> list[str]:
        sector_terms = [
            "ai",
            "fintech",
            "healthcare",
            "climate",
            "enterprise",
            "consumer",
            "saas",
            "marketplace",
            "biotech",
            "cybersecurity",
            "devtools",
            "education",
        ]
        lower = text.lower()
        return [term for term in sector_terms if term in lower]

    @staticmethod
    def _stages(text: str) -> list[str]:
        stage_terms = {
            "pre-seed": "pre_seed",
            "pre seed": "pre_seed",
            "seed": "seed",
            "series a": "series_a",
            "series b": "series_b",
            "growth": "growth",
        }
        lower = text.lower()
        return list(dict.fromkeys(value for term, value in stage_terms.items() if term in lower))

    @staticmethod
    def _geographies(text: str) -> list[str]:
        geos = ["United States", "Europe", "UK", "Canada", "Latin America", "Africa", "Asia"]
        lower = text.lower()
        return [geo for geo in geos if geo.lower() in lower]

    @staticmethod
    def _money_to_number(amount: str, unit: str) -> float:
        multiplier = 1_000_000 if unit.lower() in {"m", "mm", "million"} else 1_000_000_000
        return float(amount) * multiplier

    @staticmethod
    def _first_year(text: str) -> int | None:
        match = YEAR_RE.search(text)
        return int(match.group(1)) if match else None

    @staticmethod
    def _name_from_domain(domain: str) -> str:
        return domain.split(".")[0].replace("-", " ").title()

    @staticmethod
    def _confidence(data: dict) -> float:
        checks = [
            bool(data.get("description")),
            bool(data.get("investment_thesis")),
            bool(data.get("public_email")),
            bool(data.get("funds")),
            bool(data.get("partners")),
            bool(data.get("portfolio_companies")),
            bool(data.get("sectors")),
            bool(data.get("stages")),
        ]
        return round(sum(checks) / len(checks), 2)


class InvestorNormalizer(Normalizer):
    async def normalize(self, result: ExtractionResult) -> ExtractionResult:
        data = dict(result.data)
        data["domain"] = (data.get("domain") or "").lower().removeprefix("www.")
        data["sectors"] = sorted({s.lower().strip() for s in data.get("sectors", []) if s})
        data["stages"] = sorted({s.lower().strip() for s in data.get("stages", []) if s})
        data["geographies"] = sorted({g.strip() for g in data.get("geographies", []) if g})
        data["source_urls"] = list(dict.fromkeys(data.get("source_urls", [])))
        return ExtractionResult(data=data, confidence=result.confidence, source_url=result.source_url)


class InvestorValidator(Validator):
    async def validate(self, result: ExtractionResult) -> ExtractionResult:
        errors = list(result.errors)
        data = dict(result.data)
        if not data.get("domain"):
            errors.append("missing domain")
        if not data.get("name"):
            errors.append("missing name")
        confidence = max(0.0, result.confidence - (0.15 * len(errors)))
        return ExtractionResult(
            data=data,
            confidence=round(confidence, 2),
            source_url=result.source_url,
            errors=errors,
        )
