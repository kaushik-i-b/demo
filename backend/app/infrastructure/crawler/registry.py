"""Plugin registry for crawler components."""

from __future__ import annotations

from dataclasses import dataclass, field

from app.infrastructure.crawler.base import Crawler, Extractor, Normalizer, Validator
from app.infrastructure.crawler.extractors import (
    InvestorNormalizer,
    InvestorValidator,
    InvestorWebsiteExtractor,
)
from app.infrastructure.crawler.http_crawler import HttpCrawler
from app.infrastructure.crawler.scrapy_crawler import ScrapyCrawler


@dataclass
class CrawlerRegistry:
    crawlers: dict[str, Crawler] = field(default_factory=dict)
    extractors: dict[str, Extractor] = field(default_factory=dict)
    normalizers: dict[str, Normalizer] = field(default_factory=dict)
    validators: dict[str, Validator] = field(default_factory=dict)

    def register_defaults(self) -> "CrawlerRegistry":
        self.crawlers["http"] = HttpCrawler()
        self.crawlers["scrapy"] = ScrapyCrawler()
        self.extractors["investor"] = InvestorWebsiteExtractor()
        self.normalizers["investor"] = InvestorNormalizer()
        self.validators["investor"] = InvestorValidator()
        return self

    def crawler(self, name: str = "http") -> Crawler:
        return self.crawlers[name]

    def extractor(self, name: str = "investor") -> Extractor:
        return self.extractors[name]

    def normalizer(self, name: str = "investor") -> Normalizer:
        return self.normalizers[name]

    def validator(self, name: str = "investor") -> Validator:
        return self.validators[name]


def default_registry() -> CrawlerRegistry:
    return CrawlerRegistry().register_defaults()
