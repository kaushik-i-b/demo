"""HTTP crawler with robots.txt support, rate limiting, and text extraction."""

from __future__ import annotations

import asyncio
import time
from collections import deque
from urllib.parse import urljoin, urlparse
from urllib.robotparser import RobotFileParser

import httpx
import trafilatura
from bs4 import BeautifulSoup

from app.core.config import get_settings
from app.infrastructure.crawler.base import CrawledPage, Crawler


class HttpCrawler(Crawler):
    def __init__(self) -> None:
        settings = get_settings()
        self.user_agent = settings.crawler_user_agent
        self.respect_robots = settings.crawler_respect_robots
        self.rate_limit_seconds = settings.crawler_rate_limit_seconds
        self.max_pages = settings.crawler_max_pages_per_domain
        self.timeout = settings.crawler_request_timeout
        self._robots_cache: dict[str, RobotFileParser] = {}
        self._last_request_at: dict[str, float] = {}

    async def crawl(self, url: str, *, max_pages: int | None = None) -> list[CrawledPage]:
        max_pages = max_pages or self.max_pages
        start = self._normalize_url(url)
        domain = self._domain(start)
        queue: deque[str] = deque([start])
        seen: set[str] = set()
        pages: list[CrawledPage] = []

        async with httpx.AsyncClient(
            headers={"User-Agent": self.user_agent},
            follow_redirects=True,
            timeout=self.timeout,
        ) as client:
            while queue and len(pages) < max_pages:
                current = queue.popleft()
                if current in seen or self._domain(current) != domain:
                    continue
                seen.add(current)
                if not await self._allowed(client, current):
                    pages.append(
                        CrawledPage(
                            url=current,
                            domain=domain,
                            status_code=None,
                            error="Blocked by robots.txt",
                        )
                    )
                    continue
                page = await self._fetch(client, current, domain)
                pages.append(page)
                if not page.success:
                    continue
                for link in page.links:
                    if self._domain(link) == domain and link not in seen:
                        queue.append(link)
        return pages

    async def _fetch(
        self,
        client: httpx.AsyncClient,
        url: str,
        domain: str,
    ) -> CrawledPage:
        await self._rate_limit(domain)
        try:
            response = await client.get(url)
            html = response.text
            soup = BeautifulSoup(html, "lxml")
            title = soup.title.string.strip() if soup.title and soup.title.string else None
            text = trafilatura.extract(html, url=url) or soup.get_text(" ", strip=True)
            links = self._extract_links(soup, url)
            return CrawledPage(
                url=str(response.url),
                domain=domain,
                status_code=response.status_code,
                html=html,
                text=text,
                title=title,
                links=links,
            )
        except Exception as exc:
            return CrawledPage(url=url, domain=domain, status_code=None, error=str(exc))

    async def _allowed(self, client: httpx.AsyncClient, url: str) -> bool:
        if not self.respect_robots:
            return True
        domain = self._domain(url)
        parser = self._robots_cache.get(domain)
        if parser is None:
            parser = RobotFileParser()
            robots_url = f"{urlparse(url).scheme}://{domain}/robots.txt"
            try:
                response = await client.get(robots_url)
                parser.parse(response.text.splitlines() if response.status_code < 400 else [])
            except Exception:
                parser.parse([])
            self._robots_cache[domain] = parser
        return parser.can_fetch(self.user_agent, url)

    async def _rate_limit(self, domain: str) -> None:
        last = self._last_request_at.get(domain)
        now = time.monotonic()
        if last is not None:
            wait_for = self.rate_limit_seconds - (now - last)
            if wait_for > 0:
                await asyncio.sleep(wait_for)
        self._last_request_at[domain] = time.monotonic()

    @staticmethod
    def _extract_links(soup: BeautifulSoup, base_url: str) -> list[str]:
        keywords = ("team", "portfolio", "companies", "thesis", "fund", "about", "contact")
        links: list[str] = []
        for tag in soup.find_all("a", href=True):
            href = urljoin(base_url, tag["href"]).split("#")[0]
            path = urlparse(href).path.lower()
            if any(keyword in path for keyword in keywords):
                links.append(href)
        return list(dict.fromkeys(links))

    @staticmethod
    def _normalize_url(url: str) -> str:
        return url if "://" in url else f"https://{url}"

    @staticmethod
    def _domain(url: str) -> str:
        parsed = urlparse(url if "://" in url else f"https://{url}")
        return (parsed.netloc or parsed.path).lower().removeprefix("www.")
