"""Rules-based fundraising recommendations."""

from __future__ import annotations

from uuid import UUID

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.models import (
    InvestorMatch,
    PipelineEntry,
    PipelineStatus,
    Recommendation,
)


class RecommendationService:
    def __init__(self, session: AsyncSession) -> None:
        self.session = session

    async def refresh_for_startup(self, startup_id: UUID) -> list[Recommendation]:
        existing = await self.list_for_startup(startup_id, include_dismissed=False)
        for item in existing:
            await self.session.delete(item)
        recommendations = await self._build(startup_id)
        self.session.add_all(recommendations)
        await self.session.flush()
        return recommendations

    async def list_for_startup(
        self,
        startup_id: UUID,
        *,
        include_dismissed: bool = False,
    ) -> list[Recommendation]:
        stmt = select(Recommendation).where(Recommendation.startup_id == startup_id)
        if not include_dismissed:
            stmt = stmt.where(Recommendation.is_dismissed.is_(False))
        stmt = stmt.order_by(Recommendation.priority.desc(), Recommendation.created_at.desc())
        return list((await self.session.execute(stmt)).scalars().all())

    async def dismiss(self, recommendation_id: UUID) -> Recommendation | None:
        item = await self.session.get(Recommendation, recommendation_id)
        if item is None:
            return None
        item.is_dismissed = True
        await self.session.flush()
        return item

    async def _build(self, startup_id: UUID) -> list[Recommendation]:
        top_matches = list(
            (
                await self.session.execute(
                    select(InvestorMatch)
                    .where(InvestorMatch.startup_id == startup_id)
                    .order_by(InvestorMatch.score.desc())
                    .limit(10)
                )
            )
            .scalars()
            .all()
        )
        pipeline_entries = list(
            (
                await self.session.execute(
                    select(PipelineEntry).where(PipelineEntry.startup_id == startup_id)
                )
            )
            .scalars()
            .all()
        )
        contacted = {entry.investor_id for entry in pipeline_entries}
        recommendations: list[Recommendation] = []
        for match in top_matches:
            if match.score >= 70 and match.investor_id not in contacted:
                recommendations.append(
                    Recommendation(
                        startup_id=startup_id,
                        category="outreach",
                        title="Add high-fit investor to pipeline",
                        explanation=(
                            f"Investor match score is {match.score:.0f}/100 and "
                            "the investor is not yet in the fundraising pipeline."
                        ),
                        priority=match.score,
                        related_investor_id=match.investor_id,
                        metadata_={"match_id": str(match.id)},
                    )
                )
        stale = [
            entry
            for entry in pipeline_entries
            if entry.status in {PipelineStatus.PROSPECT, PipelineStatus.RESEARCH}
        ]
        if len(stale) >= 5:
            recommendations.append(
                Recommendation(
                    startup_id=startup_id,
                    category="pipeline",
                    title="Move researched prospects into outreach",
                    explanation=(
                        f"{len(stale)} investors are still early in the pipeline. "
                        "Prioritize the strongest fits for outreach."
                    ),
                    priority=60.0,
                    metadata_={"count": len(stale)},
                )
            )
        if not top_matches:
            recommendations.append(
                Recommendation(
                    startup_id=startup_id,
                    category="matching",
                    title="Refresh investor matches",
                    explanation="No investor matches exist for this startup yet.",
                    priority=50.0,
                )
            )
        return recommendations
