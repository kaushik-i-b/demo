"""Deterministic investor matching service."""

from __future__ import annotations

import re
from datetime import datetime, timedelta, timezone
from uuid import UUID

from sqlalchemy import inspect, select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.application.services.startup_service import StartupService
from app.infrastructure.ai.ollama_client import get_ollama_client
from app.infrastructure.ai.prompts import MATCH_EXPLAIN_SYSTEM, match_explain_prompt
from app.infrastructure.database.models import Investor, InvestorMatch, Startup
from app.infrastructure.repositories.investor_repo import InvestorRepository
from app.infrastructure.repositories.startup_repo import StartupRepository

WEIGHTS = {
    "sector": 25.0,
    "stage": 20.0,
    "country": 15.0,
    "business_model": 10.0,
    "portfolio_similarity": 15.0,
    "thesis": 10.0,
    "recent": 5.0,
}


class MatchingService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session
        self.startups = StartupRepository(session)
        self.investors = InvestorRepository(session)
        self.ollama = get_ollama_client()

    async def refresh_matches(
        self,
        startup_id: UUID,
        *,
        limit: int = 50,
        explain: bool = True,
    ) -> list[InvestorMatch]:
        startup = await self.startups.get(startup_id)
        if startup is None:
            return []
        investors = await self.investors.active_for_matching(limit=max(limit * 4, limit))
        scored = [self.score(startup, investor) for investor in investors]
        scored.sort(key=lambda row: row[1]["total"], reverse=True)

        matches: list[InvestorMatch] = []
        for investor, breakdown in scored[:limit]:
            explanation = await self._explain(startup, investor, breakdown) if explain else {}
            match = await self._upsert_match(
                startup,
                investor,
                breakdown,
                reasoning=explanation.get("reasoning"),
                strengths=explanation.get("strengths") or [],
                weaknesses=explanation.get("weaknesses") or [],
                recommendations=explanation.get("recommendations") or [],
            )
            matches.append(match)
        return matches

    async def list_matches(self, startup_id: UUID, *, limit: int = 50) -> list[InvestorMatch]:
        stmt = (
            select(InvestorMatch)
            .where(InvestorMatch.startup_id == startup_id)
            .options(selectinload(InvestorMatch.investor))
            .order_by(InvestorMatch.score.desc())
            .limit(limit)
        )
        return list((await self.session.execute(stmt)).scalars().unique().all())

    def score(self, startup: Startup, investor: Investor) -> tuple[Investor, dict]:
        sector_score, sector_evidence = self._sector_score(startup, investor)
        stage_score, stage_evidence = self._stage_score(startup, investor)
        country_score, country_evidence = self._country_score(startup, investor)
        business_score, business_evidence = self._business_model_score(startup, investor)
        portfolio_score, portfolio_evidence = self._portfolio_score(startup, investor)
        thesis_score, thesis_evidence = self._thesis_score(startup, investor)
        recent_score, recent_evidence = self._recent_score(investor)

        total = (
            sector_score
            + stage_score
            + country_score
            + business_score
            + portfolio_score
            + thesis_score
            + recent_score
        )
        breakdown = {
            "sector": round(sector_score, 2),
            "stage": round(stage_score, 2),
            "country": round(country_score, 2),
            "business_model": round(business_score, 2),
            "portfolio_similarity": round(portfolio_score, 2),
            "thesis": round(thesis_score, 2),
            "recent": round(recent_score, 2),
            "total": round(total, 2),
            "weights": WEIGHTS,
            "evidence": {
                "sector": sector_evidence,
                "stage": stage_evidence,
                "country": country_evidence,
                "business_model": business_evidence,
                "portfolio_similarity": portfolio_evidence,
                "thesis": thesis_evidence,
                "recent": recent_evidence,
            },
        }
        return investor, breakdown

    async def _upsert_match(
        self,
        startup: Startup,
        investor: Investor,
        breakdown: dict,
        *,
        reasoning: str | None,
        strengths: list[str],
        weaknesses: list[str],
        recommendations: list[str],
    ) -> InvestorMatch:
        stmt = select(InvestorMatch).where(
            InvestorMatch.startup_id == startup.id,
            InvestorMatch.investor_id == investor.id,
        )
        match = (await self.session.execute(stmt)).scalars().first()
        if match is None:
            match = InvestorMatch(startup_id=startup.id, investor_id=investor.id)
            self.session.add(match)
        match.score = float(breakdown["total"])
        match.score_breakdown = breakdown
        match.reasoning = reasoning or self._rules_reasoning(startup, investor, breakdown)
        match.strengths = strengths or self._rules_strengths(breakdown)
        match.weaknesses = weaknesses or self._rules_weaknesses(breakdown)
        match.recommendations = recommendations or self._rules_recommendations(breakdown)
        await self.session.flush()
        await self.session.refresh(match, attribute_names=["investor"])
        return match

    async def _explain(
        self,
        startup: Startup,
        investor: Investor,
        breakdown: dict,
    ) -> dict:
        fallback = {
            "reasoning": self._rules_reasoning(startup, investor, breakdown),
            "strengths": self._rules_strengths(breakdown),
            "weaknesses": self._rules_weaknesses(breakdown),
            "recommendations": self._rules_recommendations(breakdown),
        }
        return await self.ollama.chat_json_safe(
            match_explain_prompt(
                StartupService.to_profile_dict(startup),
                self._investor_profile(investor),
                breakdown["total"],
                breakdown,
            ),
            system=MATCH_EXPLAIN_SYSTEM,
            temperature=0.1,
            fallback=fallback,
        )

    @staticmethod
    def _sector_score(startup: Startup, investor: Investor) -> tuple[float, dict]:
        startup_sectors = {s.lower() for s in startup.sectors or []}
        investor_sectors = {s.lower() for s in investor.sectors or []}
        if not startup_sectors or not investor_sectors:
            return 0.0, {"matched": [], "reason": "missing sector data"}
        overlap = startup_sectors & investor_sectors
        score = WEIGHTS["sector"] * (len(overlap) / len(startup_sectors))
        return score, {"matched": sorted(overlap)}

    @staticmethod
    def _stage_score(startup: Startup, investor: Investor) -> tuple[float, dict]:
        stage = startup.stage.value
        stages = {s.lower().replace("-", "_").replace(" ", "_") for s in investor.stages or []}
        if not stages:
            return 0.0, {"reason": "missing investor stage data"}
        if stage in stages:
            return WEIGHTS["stage"], {"matched": stage}
        stage_order = [
            "idea",
            "pre_seed",
            "seed",
            "series_a",
            "series_b",
            "series_c",
            "growth",
        ]
        if stage in stage_order:
            idx = stage_order.index(stage)
            near = {stage_order[i] for i in range(max(0, idx - 1), min(len(stage_order), idx + 2))}
            if stages & near:
                return WEIGHTS["stage"] * 0.5, {"near_match": sorted(stages & near)}
        return 0.0, {"reason": "stage mismatch"}

    @staticmethod
    def _country_score(startup: Startup, investor: Investor) -> tuple[float, dict]:
        startup_geo = startup.geography.lower()
        geos = [g.lower() for g in investor.geographies or []]
        if not startup_geo or not geos:
            return 0.0, {"reason": "missing geography data"}
        for geo in geos:
            if geo in startup_geo or startup_geo in geo or geo in {"global", "worldwide"}:
                return WEIGHTS["country"], {"matched": geo}
        return 0.0, {"reason": "geography mismatch"}

    @staticmethod
    def _business_model_score(startup: Startup, investor: Investor) -> tuple[float, dict]:
        if not startup.business_model:
            return 0.0, {"reason": "missing startup business model"}
        text = " ".join(
            [
                investor.description or "",
                investor.investment_thesis or "",
                " ".join(investor.sectors or []),
            ]
        ).lower()
        model_tokens = MatchingService._tokens(startup.business_model)
        if not model_tokens or not text:
            return 0.0, {"reason": "missing investor text"}
        matched = sorted(token for token in model_tokens if token in text)
        score = WEIGHTS["business_model"] if matched else 0.0
        return score, {"matched_terms": matched}

    @staticmethod
    def _portfolio_companies(investor: Investor) -> list:
        """Avoid sync lazy-loads under AsyncSession (greenlet_spawn errors)."""
        state = inspect(investor)
        if "portfolio_companies" in state.unloaded:
            return []
        return list(investor.portfolio_companies or [])

    @staticmethod
    def _portfolio_score(startup: Startup, investor: Investor) -> tuple[float, dict]:
        startup_terms = set(startup.sectors or []) | MatchingService._tokens(
            startup.product_description
        )
        companies = MatchingService._portfolio_companies(investor)
        if not startup_terms or not companies:
            return 0.0, {"reason": "missing portfolio data"}
        best_score = 0.0
        best_company = None
        for company in companies:
            company_terms = MatchingService._tokens(
                " ".join([company.sector or "", company.description or ""])
            )
            overlap = {term.lower() for term in startup_terms} & company_terms
            similarity = len(overlap) / max(len({term.lower() for term in startup_terms}), 1)
            if similarity > best_score:
                best_score = similarity
                best_company = company.name
        return WEIGHTS["portfolio_similarity"] * min(best_score, 1.0), {
            "best_company": best_company,
            "similarity": round(best_score, 3),
        }

    @staticmethod
    def _thesis_score(startup: Startup, investor: Investor) -> tuple[float, dict]:
        thesis = (investor.investment_thesis or investor.description or "").lower()
        if not thesis:
            return 0.0, {"reason": "missing thesis"}
        terms = set(startup.sectors or [])
        terms |= {startup.stage.value, startup.geography}
        terms |= MatchingService._tokens(startup.business_model or "")
        matched = sorted({term.lower() for term in terms if term and term.lower() in thesis})
        ratio = len(matched) / max(len(terms), 1)
        return WEIGHTS["thesis"] * min(ratio * 2, 1.0), {"matched_terms": matched}

    @staticmethod
    def _recent_score(investor: Investor) -> tuple[float, dict]:
        if investor.last_crawled_at is None:
            return 0.0, {"reason": "never crawled"}
        cutoff = datetime.now(timezone.utc) - timedelta(days=180)
        crawled_at = investor.last_crawled_at
        if crawled_at.tzinfo is None:
            crawled_at = crawled_at.replace(tzinfo=timezone.utc)
        if crawled_at >= cutoff:
            return WEIGHTS["recent"], {"last_crawled_at": crawled_at.isoformat()}
        return WEIGHTS["recent"] * 0.25, {"last_crawled_at": crawled_at.isoformat()}

    @staticmethod
    def _tokens(text: str) -> set[str]:
        return {token for token in re.findall(r"[a-z0-9]{3,}", text.lower())}

    @staticmethod
    def _investor_profile(investor: Investor) -> dict:
        return {
            "id": str(investor.id),
            "name": investor.name,
            "type": investor.investor_type.value,
            "domain": investor.domain,
            "description": investor.description,
            "investment_thesis": investor.investment_thesis,
            "stages": investor.stages or [],
            "sectors": investor.sectors or [],
            "geographies": investor.geographies or [],
            "portfolio_companies": [
                {
                    "name": company.name,
                    "sector": company.sector,
                    "description": company.description,
                }
                for company in MatchingService._portfolio_companies(investor)
            ],
        }

    @staticmethod
    def _rules_reasoning(startup: Startup, investor: Investor, breakdown: dict) -> str:
        return (
            f"{investor.name} scored {breakdown['total']}/100 for {startup.name} "
            "using deterministic rules across sector, stage, geography, business "
            "model, portfolio, thesis, and data recency."
        )

    @staticmethod
    def _rules_strengths(breakdown: dict) -> list[str]:
        return [
            key.replace("_", " ")
            for key, value in breakdown.items()
            if key in WEIGHTS and value >= WEIGHTS[key] * 0.75
        ]

    @staticmethod
    def _rules_weaknesses(breakdown: dict) -> list[str]:
        return [
            key.replace("_", " ")
            for key, value in breakdown.items()
            if key in WEIGHTS and value <= WEIGHTS[key] * 0.25
        ]

    @staticmethod
    def _rules_recommendations(breakdown: dict) -> list[str]:
        weaknesses = MatchingService._rules_weaknesses(breakdown)
        return [f"Verify {weakness} fit before outreach" for weakness in weaknesses[:3]]
