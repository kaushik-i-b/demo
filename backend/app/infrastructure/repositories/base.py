"""Generic async SQLAlchemy repository helpers."""

from __future__ import annotations

from collections.abc import Sequence
from typing import Any, Generic, TypeVar
from uuid import UUID

from sqlalchemy import Select, delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.infrastructure.database.session import Base

ModelT = TypeVar("ModelT", bound=Base)


class AsyncRepository(Generic[ModelT]):
    """Small generic repository around an AsyncSession and a mapped model."""

    model: type[ModelT]

    def __init__(self, session: AsyncSession, model: type[ModelT] | None = None) -> None:
        self.session = session
        if model is not None:
            self.model = model

    async def get(self, id_: UUID) -> ModelT | None:
        return await self.session.get(self.model, id_)

    async def list(
        self,
        *,
        offset: int = 0,
        limit: int = 100,
        order_by: Any | None = None,
    ) -> list[ModelT]:
        stmt = select(self.model)
        if order_by is not None:
            stmt = stmt.order_by(order_by)
        stmt = stmt.offset(offset).limit(limit)
        return list((await self.session.execute(stmt)).scalars().unique().all())

    async def count(self, stmt: Select[Any] | None = None) -> int:
        count_stmt = select(func.count()).select_from(self.model)
        if stmt is not None:
            count_stmt = select(func.count()).select_from(stmt.subquery())
        return int((await self.session.execute(count_stmt)).scalar_one())

    async def create(self, data: dict[str, Any]) -> ModelT:
        obj = self.model(**data)
        self.session.add(obj)
        await self.session.flush()
        await self.session.refresh(obj)
        return obj

    async def update(self, obj: ModelT, data: dict[str, Any]) -> ModelT:
        for key, value in data.items():
            if value is not None or hasattr(obj, key):
                setattr(obj, key, value)
        await self.session.flush()
        await self.session.refresh(obj)
        return obj

    async def delete(self, obj: ModelT) -> None:
        await self.session.delete(obj)
        await self.session.flush()

    async def delete_by_id(self, id_: UUID) -> bool:
        result = await self.session.execute(
            delete(self.model).where(self.model.id == id_)
        )
        await self.session.flush()
        return bool(result.rowcount)

    async def scalar_list(self, stmt: Select[Any]) -> list[ModelT]:
        return list((await self.session.execute(stmt)).scalars().unique().all())

    async def first(self, stmt: Select[Any]) -> ModelT | None:
        return (await self.session.execute(stmt)).scalars().unique().first()

    async def execute_all(self, stmt: Select[Any]) -> Sequence[Any]:
        return (await self.session.execute(stmt)).all()
