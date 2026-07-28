"""In-memory asyncio pub/sub hub for sourcing job progress."""

from __future__ import annotations

import asyncio
from collections import defaultdict
from uuid import UUID


class ProgressHub:
    def __init__(self) -> None:
        self._subscribers: dict[str, set[asyncio.Queue[dict]]] = defaultdict(set)
        self._lock = asyncio.Lock()

    async def subscribe(self, job_id: UUID | str) -> asyncio.Queue[dict]:
        queue: asyncio.Queue[dict] = asyncio.Queue(maxsize=100)
        async with self._lock:
            self._subscribers[str(job_id)].add(queue)
        return queue

    async def unsubscribe(self, job_id: UUID | str, queue: asyncio.Queue[dict]) -> None:
        async with self._lock:
            subscribers = self._subscribers.get(str(job_id))
            if not subscribers:
                return
            subscribers.discard(queue)
            if not subscribers:
                self._subscribers.pop(str(job_id), None)

    async def publish(self, job_id: UUID | str, event: dict) -> None:
        async with self._lock:
            subscribers = list(self._subscribers.get(str(job_id), set()))
        for queue in subscribers:
            try:
                queue.put_nowait(event)
            except asyncio.QueueFull:
                try:
                    queue.get_nowait()
                except asyncio.QueueEmpty:
                    pass
                queue.put_nowait(event)


progress_hub = ProgressHub()
