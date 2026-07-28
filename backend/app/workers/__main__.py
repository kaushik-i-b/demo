"""Run FundRaise AI workers with `python -m app.workers`."""

from __future__ import annotations

import asyncio

from app.workers.scheduler import run_scheduler


def main() -> None:
    asyncio.run(run_scheduler())


if __name__ == "__main__":
    main()
