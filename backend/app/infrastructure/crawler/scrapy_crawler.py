"""Scrapy-based crawler plugin for deeper multi-page site discovery.

Respects robots.txt via Scrapy's built-in middleware.
Playwright is not used here — only enable JS rendering via a separate
plugin when a specific domain requires it.
"""

from __future__ import annotations

from typing import Any
from urllib.parse import urljoin, urlparse

import scrapy
from scrapy.crawler import CrawlerProcess
from scrapy.linkextractors import LinkExtractor
from scrapy.spiders import CrawlSpider, Rule

from app.core.config import get_settings
from app.core.logging import get_logger
from app.infrastructure.crawler.base import CrawledPage, Crawler

logger = get_logger(__name__)

INTERESTING_PATHS = (
    "about",
    "team",
    "people",
    "partners",
    "portfolio",
    "companies",
    "thesis",
    "approach",
    "invest",
    "contact",
    "fund",
)


class ScrapyCrawler(Crawler):
    """Multi-page crawler plugin backed by Scrapy."""

    name = "scrapy"

    def __init__(self) -> None:
        settings = get_settings()
        self.user_agent = settings.crawler_user_agent
        self.max_pages = settings.crawler_max_pages_per_domain
        self.delay = settings.crawler_rate_limit_seconds

    async def crawl(self, url: str, *, max_pages: int | None = None) -> list[CrawledPage]:
        limit = max_pages or min(self.max_pages, 20)
        pages_box: dict[str, list[CrawledPage]] = {"pages": []}
        parsed = urlparse(url)
        domain = parsed.netloc.removeprefix("www.")

        class _CollectingSpider(CrawlSpider):
            name = "fundraise_investor_site"
            allowed_domains = [domain]
            start_urls = [url]
            rules = (
                Rule(
                    LinkExtractor(
                        allow=(
                            r"/(about|team|people|partners|portfolio|companies|"
                            r"thesis|approach|invest|contact|fund)"
                        ),
                        deny_extensions=("pdf", "jpg", "png", "gif", "svg", "zip"),
                    ),
                    callback="parse_page",
                    follow=True,
                ),
            )

            def parse_start_url(self, response: scrapy.http.Response) -> Any:
                return self.parse_page(response)

            def parse_page(self, response: scrapy.http.Response) -> Any:
                if len(pages_box["pages"]) >= limit:
                    return
                text = " ".join(response.css("body *::text").getall())
                text = " ".join(text.split())[:50000]
                links = [
                    response.urljoin(href)
                    for href in response.css("a::attr(href)").getall()[:100]
                ]
                pages_box["pages"].append(
                    CrawledPage(
                        url=response.url,
                        domain=domain,
                        status_code=response.status,
                        html=response.text[:200000],
                        text=text,
                        title=(response.css("title::text").get() or "").strip() or None,
                        links=links,
                    )
                )

        def run_spider() -> None:
            process = CrawlerProcess(
                settings={
                    "ROBOTSTXT_OBEY": True,
                    "DOWNLOAD_DELAY": self.delay,
                    "CONCURRENT_REQUESTS_PER_DOMAIN": 1,
                    "USER_AGENT": self.user_agent,
                    "LOG_ENABLED": False,
                    "TELNETCONSOLE_ENABLED": False,
                    "COOKIES_ENABLED": False,
                }
            )
            process.crawl(_CollectingSpider)
            process.start(install_signal_handlers=False)

        try:
            import asyncio
            from concurrent.futures import ThreadPoolExecutor

            loop = asyncio.get_running_loop()
            with ThreadPoolExecutor(max_workers=1) as pool:
                await loop.run_in_executor(pool, run_spider)
        except Exception as exc:
            logger.warning("scrapy_crawl_failed", url=url, error=str(exc))
            return [
                CrawledPage(
                    url=url,
                    domain=domain,
                    status_code=None,
                    error=str(exc),
                )
            ]

        if not pages_box["pages"]:
            return [
                CrawledPage(
                    url=url,
                    domain=domain,
                    status_code=None,
                    error="No pages collected",
                )
            ]
        return pages_box["pages"]


def seed_urls_for_domain(base_url: str) -> list[str]:
    """Generate likely public investor page URLs for a domain homepage."""
    parsed = urlparse(base_url)
    origin = f"{parsed.scheme}://{parsed.netloc}"
    return [urljoin(origin + "/", path) for path in INTERESTING_PATHS]
