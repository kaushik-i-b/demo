"""Curated public investor seed catalog used when live search is unavailable.

Domains and firm metadata are drawn from well-known public investor websites.
This keeps demos and self-hosted deploys useful when DuckDuckGo rate-limits or
blocks the host IP — discovery still returns crawlable investor domains.
"""

from __future__ import annotations

from typing import Any


SEED_INVESTORS: list[dict[str, Any]] = [
    {
        "name": "Sequoia Capital",
        "domain": "sequoiacap.com",
        "website": "https://www.sequoiacap.com",
        "investor_type": "vc",
        "sectors": ["ai", "saas", "fintech", "healthcare", "consumer"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "India", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 100_000_000,
        "investment_thesis": "Partner with daring founders from idea to IPO across technology sectors.",
        "public_email": None,
    },
    {
        "name": "Accel",
        "domain": "accel.com",
        "website": "https://www.accel.com",
        "investor_type": "vc",
        "sectors": ["saas", "ai", "fintech", "consumer", "enterprise"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "India", "Europe", "Global"],
        "check_size_min": 250_000,
        "check_size_max": 50_000_000,
        "investment_thesis": "Early and growth partner for category-defining software and consumer companies.",
        "public_email": None,
    },
    {
        "name": "a16z",
        "domain": "a16z.com",
        "website": "https://a16z.com",
        "investor_type": "vc",
        "sectors": ["ai", "crypto", "bio", "fintech", "enterprise", "games"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 150_000_000,
        "investment_thesis": "Software is eating the world — invest across crypto, AI, bio, and enterprise.",
        "public_email": None,
    },
    {
        "name": "Lightspeed Venture Partners",
        "domain": "lsvp.com",
        "website": "https://lsvp.com",
        "investor_type": "vc",
        "sectors": ["enterprise", "consumer", "fintech", "health", "ai"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "India", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 50_000_000,
        "investment_thesis": "Multi-stage investor backing transformative enterprise and consumer startups.",
        "public_email": None,
    },
    {
        "name": "Bessemer Venture Partners",
        "domain": "bvp.com",
        "website": "https://www.bvp.com",
        "investor_type": "vc",
        "sectors": ["saas", "cloud", "healthcare", "fintech", "consumer"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "India", "Israel", "Global"],
        "check_size_min": 1_000_000,
        "check_size_max": 50_000_000,
        "investment_thesis": "Cloud and SaaS specialist from seed through growth.",
        "public_email": None,
    },
    {
        "name": "Greylock Partners",
        "domain": "greylock.com",
        "website": "https://greylock.com",
        "investor_type": "vc",
        "sectors": ["enterprise", "consumer", "ai", "security", "fintech"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["United States", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 30_000_000,
        "investment_thesis": "Early-stage investor in consumer and enterprise software.",
        "public_email": None,
    },
    {
        "name": "Index Ventures",
        "domain": "indexventures.com",
        "website": "https://www.indexventures.com",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "gaming", "ai", "marketplace"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["Europe", "United States", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 50_000_000,
        "investment_thesis": "Transatlantic firm backing ambitious founders from seed to scale.",
        "public_email": None,
    },
    {
        "name": "General Catalyst",
        "domain": "generalcatalyst.com",
        "website": "https://www.generalcatalyst.com",
        "investor_type": "vc",
        "sectors": ["healthcare", "fintech", "enterprise", "ai", "climate"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 100_000_000,
        "investment_thesis": "Invest in powerful, positive change across applied AI and resilient companies.",
        "public_email": None,
    },
    {
        "name": "Insight Partners",
        "domain": "insightpartners.com",
        "website": "https://www.insightpartners.com",
        "investor_type": "vc",
        "sectors": ["saas", "software", "ai", "cybersecurity"],
        "stages": ["series_a", "series_b", "growth"],
        "geographies": ["United States", "Europe", "Global"],
        "check_size_min": 10_000_000,
        "check_size_max": 500_000_000,
        "investment_thesis": "Scale-up investor for software and internet companies.",
        "public_email": None,
    },
    {
        "name": "Tiger Global",
        "domain": "tigerglobal.com",
        "website": "https://www.tigerglobal.com",
        "investor_type": "vc",
        "sectors": ["internet", "software", "fintech", "consumer"],
        "stages": ["series_a", "series_b", "growth"],
        "geographies": ["United States", "India", "Global"],
        "check_size_min": 5_000_000,
        "check_size_max": 200_000_000,
        "investment_thesis": "Global growth investor in internet and software.",
        "public_email": None,
    },
    {
        "name": "Peak XV Partners",
        "domain": "peakxv.com",
        "website": "https://www.peakxv.com",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "consumer", "ai", "healthcare"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["India", "Southeast Asia", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 50_000_000,
        "investment_thesis": "Partner to exceptional founders building for India and Southeast Asia.",
        "public_email": None,
    },
    {
        "name": "Blume Ventures",
        "domain": "blume.vc",
        "website": "https://blume.vc",
        "investor_type": "vc",
        "sectors": ["saas", "consumer", "fintech", "deeptech", "ai"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["India"],
        "check_size_min": 250_000,
        "check_size_max": 5_000_000,
        "investment_thesis": "Early-stage Indian venture firm backing category creators.",
        "public_email": "hello@blume.vc",
    },
    {
        "name": "Chiratae Ventures",
        "domain": "chiratae.com",
        "website": "https://www.chiratae.com",
        "investor_type": "vc",
        "sectors": ["enterprise", "saas", "healthcare", "consumer", "fintech"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["India"],
        "check_size_min": 500_000,
        "check_size_max": 15_000_000,
        "investment_thesis": "India-focused early and growth investor across technology verticals.",
        "public_email": None,
    },
    {
        "name": "Matrix Partners India",
        "domain": "matrixpartners.in",
        "website": "https://www.matrixpartners.in",
        "investor_type": "vc",
        "sectors": ["consumer", "saas", "fintech", "healthtech", "ai"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["India"],
        "check_size_min": 500_000,
        "check_size_max": 20_000_000,
        "investment_thesis": "Early-stage investor partnering with Indian founders building category leaders.",
        "public_email": None,
    },
    {
        "name": "Elevation Capital",
        "domain": "elevationcapital.com",
        "website": "https://elevationcapital.com",
        "investor_type": "vc",
        "sectors": ["consumer", "fintech", "saas", "marketplace"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["India"],
        "check_size_min": 1_000_000,
        "check_size_max": 25_000_000,
        "investment_thesis": "Backing ambitious Indian founders from early stage through scale.",
        "public_email": None,
    },
    {
        "name": "Stellaris Venture Partners",
        "domain": "stellarisvp.com",
        "website": "https://www.stellarisvp.com",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "enterprise", "healthtech"],
        "stages": ["seed", "series_a"],
        "geographies": ["India"],
        "check_size_min": 500_000,
        "check_size_max": 8_000_000,
        "investment_thesis": "Seed and Series A investor in Indian B2B and consumer tech.",
        "public_email": None,
    },
    {
        "name": "Nexus Venture Partners",
        "domain": "nexusvp.com",
        "website": "https://www.nexusvp.com",
        "investor_type": "vc",
        "sectors": ["enterprise", "saas", "consumer", "fintech", "ai"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["India", "United States"],
        "check_size_min": 500_000,
        "check_size_max": 20_000_000,
        "investment_thesis": "India and US early-stage investor in software and internet companies.",
        "public_email": None,
    },
    {
        "name": "Kalaari Capital",
        "domain": "kalaari.com",
        "website": "https://www.kalaari.com",
        "investor_type": "vc",
        "sectors": ["consumer", "saas", "edtech", "fintech"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["India"],
        "check_size_min": 500_000,
        "check_size_max": 15_000_000,
        "investment_thesis": "Early-stage Indian VC investing in disruptive technology companies.",
        "public_email": None,
    },
    {
        "name": "India Quotient",
        "domain": "indiaquotient.com",
        "website": "https://www.indiaquotient.com",
        "investor_type": "vc",
        "sectors": ["consumer", "fintech", "saas", "marketplace"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["India"],
        "check_size_min": 100_000,
        "check_size_max": 3_000_000,
        "investment_thesis": "Seed fund investing in India-first consumer and B2B startups.",
        "public_email": None,
    },
    {
        "name": "3one4 Capital",
        "domain": "3one4capital.com",
        "website": "https://www.3one4capital.com",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "healthtech", "deeptech", "ai"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["India"],
        "check_size_min": 250_000,
        "check_size_max": 5_000_000,
        "investment_thesis": "Thesis-driven early-stage investor across Indian technology markets.",
        "public_email": None,
    },
    {
        "name": "Pi Ventures",
        "domain": "piventures.in",
        "website": "https://www.piventures.in",
        "investor_type": "vc",
        "sectors": ["ai", "deeptech", "healthtech", "enterprise"],
        "stages": ["seed", "series_a"],
        "geographies": ["India"],
        "check_size_min": 500_000,
        "check_size_max": 5_000_000,
        "investment_thesis": "AI and deep-tech focused early-stage investor in India.",
        "public_email": None,
    },
    {
        "name": "Speciale Invest",
        "domain": "specialeinvest.com",
        "website": "https://www.specialeinvest.com",
        "investor_type": "vc",
        "sectors": ["deeptech", "climate", "space", "ai", "hardware"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["India"],
        "check_size_min": 250_000,
        "check_size_max": 4_000_000,
        "investment_thesis": "Deep science and deep-tech investor backing hard-tech Indian startups.",
        "public_email": None,
    },
    {
        "name": "Y Combinator",
        "domain": "ycombinator.com",
        "website": "https://www.ycombinator.com",
        "investor_type": "accelerator",
        "sectors": ["saas", "ai", "consumer", "fintech", "biotech", "hardtech"],
        "stages": ["pre_seed", "seed"],
        "geographies": ["United States", "Global", "India"],
        "check_size_min": 125_000,
        "check_size_max": 500_000,
        "investment_thesis": "Startup accelerator funding and advising early-stage companies worldwide.",
        "public_email": None,
    },
    {
        "name": "Techstars",
        "domain": "techstars.com",
        "website": "https://www.techstars.com",
        "investor_type": "accelerator",
        "sectors": ["saas", "fintech", "health", "climate", "ai"],
        "stages": ["pre_seed", "seed"],
        "geographies": ["United States", "Europe", "Global"],
        "check_size_min": 20_000,
        "check_size_max": 220_000,
        "investment_thesis": "Global accelerator network helping founders build and scale startups.",
        "public_email": None,
    },
    {
        "name": "500 Global",
        "domain": "500.co",
        "website": "https://500.co",
        "investor_type": "accelerator",
        "sectors": ["consumer", "fintech", "saas", "marketplace"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["United States", "Global", "India", "Southeast Asia"],
        "check_size_min": 100_000,
        "check_size_max": 5_000_000,
        "investment_thesis": "Global early-stage venture firm and accelerator.",
        "public_email": None,
    },
    {
        "name": "Antler",
        "domain": "antler.co",
        "website": "https://www.antler.co",
        "investor_type": "accelerator",
        "sectors": ["saas", "fintech", "climate", "health", "ai"],
        "stages": ["pre_seed", "seed"],
        "geographies": ["Global", "India", "Southeast Asia", "Europe"],
        "check_size_min": 100_000,
        "check_size_max": 1_000_000,
        "investment_thesis": "Day-zero investor helping founders start and scale companies globally.",
        "public_email": None,
    },
    {
        "name": "First Round Capital",
        "domain": "firstround.com",
        "website": "https://www.firstround.com",
        "investor_type": "vc",
        "sectors": ["enterprise", "consumer", "fintech", "health", "ai"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["United States"],
        "check_size_min": 500_000,
        "check_size_max": 15_000_000,
        "investment_thesis": "First institutional check for ambitious technology founders.",
        "public_email": None,
    },
    {
        "name": "Initialized Capital",
        "domain": "initialized.com",
        "website": "https://initialized.com",
        "investor_type": "vc",
        "sectors": ["saas", "consumer", "fintech", "ai", "climate"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["United States"],
        "check_size_min": 250_000,
        "check_size_max": 10_000_000,
        "investment_thesis": "Early-stage investor backing technical founders building transformative products.",
        "public_email": None,
    },
    {
        "name": "Founders Fund",
        "domain": "foundersfund.com",
        "website": "https://foundersfund.com",
        "investor_type": "vc",
        "sectors": ["aerospace", "ai", "biotech", "defense", "enterprise"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "Global"],
        "check_size_min": 1_000_000,
        "check_size_max": 100_000_000,
        "investment_thesis": "Invest in companies solving hard scientific and technological problems.",
        "public_email": None,
    },
    {
        "name": "Kleiner Perkins",
        "domain": "kleinerperkins.com",
        "website": "https://www.kleinerperkins.com",
        "investor_type": "vc",
        "sectors": ["enterprise", "consumer", "healthcare", "fintech", "climate"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "Global"],
        "check_size_min": 1_000_000,
        "check_size_max": 50_000_000,
        "investment_thesis": "Early and growth investor in technology and life sciences.",
        "public_email": None,
    },
    {
        "name": "Battery Ventures",
        "domain": "battery.com",
        "website": "https://www.battery.com",
        "investor_type": "vc",
        "sectors": ["software", "saas", "industrial tech", "consumer"],
        "stages": ["seed", "series_a", "series_b", "growth"],
        "geographies": ["United States", "Europe", "Israel", "Global"],
        "check_size_min": 1_000_000,
        "check_size_max": 100_000_000,
        "investment_thesis": "Technology investor across software, services, and industrial tech.",
        "public_email": None,
    },
    {
        "name": "Atomico",
        "domain": "atomico.com",
        "website": "https://www.atomico.com",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "climate", "health", "ai"],
        "stages": ["series_a", "series_b", "growth"],
        "geographies": ["Europe", "Global"],
        "check_size_min": 5_000_000,
        "check_size_max": 50_000_000,
        "investment_thesis": "European technology investor backing category-leading companies.",
        "public_email": None,
    },
    {
        "name": "Northzone",
        "domain": "northzone.com",
        "website": "https://northzone.com",
        "investor_type": "vc",
        "sectors": ["consumer", "fintech", "saas", "climate"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["Europe", "Nordics", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 20_000_000,
        "investment_thesis": "European early-stage investor in ambitious technology companies.",
        "public_email": None,
    },
    {
        "name": "Point Nine Capital",
        "domain": "pointnine.com",
        "website": "https://www.pointnine.com",
        "investor_type": "vc",
        "sectors": ["saas", "b2b", "marketplace"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["Europe", "Global"],
        "check_size_min": 250_000,
        "check_size_max": 5_000_000,
        "investment_thesis": "Early-stage SaaS and internet investor.",
        "public_email": None,
    },
    {
        "name": "LocalGlobe",
        "domain": "localglobe.vc",
        "website": "https://www.localglobe.vc",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "marketplace", "ai"],
        "stages": ["pre_seed", "seed", "series_a"],
        "geographies": ["Europe", "United Kingdom"],
        "check_size_min": 250_000,
        "check_size_max": 5_000_000,
        "investment_thesis": "Seed investor backing European technology founders.",
        "public_email": None,
    },
    {
        "name": "East Ventures",
        "domain": "east.vc",
        "website": "https://east.vc",
        "investor_type": "vc",
        "sectors": ["consumer", "fintech", "saas", "marketplace"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["Southeast Asia", "Indonesia", "Global"],
        "check_size_min": 250_000,
        "check_size_max": 20_000_000,
        "investment_thesis": "Southeast Asia focused multi-stage venture firm.",
        "public_email": None,
    },
    {
        "name": "Jungle Ventures",
        "domain": "jungle.vc",
        "website": "https://jungle.vc",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "consumer", "enterprise"],
        "stages": ["seed", "series_a", "series_b"],
        "geographies": ["Southeast Asia", "India", "Global"],
        "check_size_min": 500_000,
        "check_size_max": 25_000_000,
        "investment_thesis": "Asia-focused venture firm investing from seed through growth.",
        "public_email": None,
    },
    {
        "name": "Wavemaker Partners",
        "domain": "wavemaker.vc",
        "website": "https://www.wavemaker.vc",
        "investor_type": "vc",
        "sectors": ["enterprise", "saas", "deeptech", "climate"],
        "stages": ["seed", "series_a"],
        "geographies": ["Southeast Asia", "United States"],
        "check_size_min": 250_000,
        "check_size_max": 5_000_000,
        "investment_thesis": "Early-stage B2B investor across Southeast Asia and the US.",
        "public_email": None,
    },
    {
        "name": "Better Capital",
        "domain": "bettercapital.vc",
        "website": "https://www.bettercapital.vc",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "consumer", "ai"],
        "stages": ["pre_seed", "seed"],
        "geographies": ["India"],
        "check_size_min": 50_000,
        "check_size_max": 1_000_000,
        "investment_thesis": "Pre-seed and seed investor for Indian technology startups.",
        "public_email": None,
    },
    {
        "name": "Prime Venture Partners",
        "domain": "primevp.in",
        "website": "https://www.primevp.in",
        "investor_type": "vc",
        "sectors": ["saas", "fintech", "enterprise", "consumer"],
        "stages": ["seed", "series_a"],
        "geographies": ["India"],
        "check_size_min": 500_000,
        "check_size_max": 5_000_000,
        "investment_thesis": "Early-stage Indian venture firm focused on product-led companies.",
        "public_email": None,
    },
]


_BY_DOMAIN = {item["domain"].lower(): item for item in SEED_INVESTORS}


def get_seed_by_domain(domain: str | None) -> dict[str, Any] | None:
    if not domain:
        return None
    cleaned = domain.lower().removeprefix("www.")
    return _BY_DOMAIN.get(cleaned)


def filter_seed_investors(
    *,
    sectors: list[str] | None = None,
    stages: list[str] | None = None,
    geographies: list[str] | None = None,
    investor_types: list[str] | None = None,
    exclude_domains: list[str] | None = None,
    limit: int = 50,
) -> list[dict[str, Any]]:
    """Rank and filter seed investors for a search profile / startup context."""
    sector_tokens = _tokens(sectors)
    stage_tokens = {_normalize_stage(s) for s in _tokens(stages)}
    geo_tokens = _tokens(geographies)
    type_tokens = {_normalize_type(t) for t in _tokens(investor_types)}
    excluded = {d.lower().removeprefix("www.") for d in (exclude_domains or []) if d}

    scored: list[tuple[int, dict[str, Any]]] = []
    for item in SEED_INVESTORS:
        domain = str(item["domain"]).lower()
        if domain in excluded:
            continue
        score = 0
        item_sectors = _tokens(item.get("sectors"))
        item_stages = {_normalize_stage(s) for s in _tokens(item.get("stages"))}
        item_geos = _tokens(item.get("geographies"))
        item_type = _normalize_type(item.get("investor_type"))

        if sector_tokens:
            overlap = len(sector_tokens & item_sectors)
            if overlap:
                score += 40 + overlap * 10
            else:
                # soft match on shared stems (ai/artificial, health/healthcare)
                if any(a in b or b in a for a in sector_tokens for b in item_sectors):
                    score += 20
                else:
                    score -= 5
        else:
            score += 5

        if stage_tokens:
            if stage_tokens & item_stages:
                score += 30
            else:
                score -= 10

        if geo_tokens:
            if any(a in b or b in a for a in geo_tokens for b in item_geos) or "global" in item_geos:
                score += 35
            else:
                score -= 15

        if type_tokens:
            if item_type in type_tokens or not type_tokens - {"vc", "venture", "venture capital"}:
                if item_type in type_tokens or item_type == "vc":
                    score += 10
            elif item_type not in type_tokens:
                score -= 20

        scored.append((score, item))

    scored.sort(key=lambda pair: (-pair[0], pair[1]["name"]))
    # Keep items with non-negative relevance; if filters are very strict, still
    # return the top matches so demos never complete with zero domains.
    positive = [item for score, item in scored if score >= 0]
    selected = positive if positive else [item for _, item in scored]
    return selected[: max(1, limit)]


def _tokens(values: list[str] | None) -> set[str]:
    tokens: set[str] = set()
    for value in values or []:
        cleaned = " ".join(str(value or "").lower().replace("_", " ").replace("-", " ").split())
        if cleaned:
            tokens.add(cleaned)
            tokens.update(cleaned.split())
    return tokens


def _normalize_stage(value: str) -> str:
    cleaned = value.lower().replace(" ", "_").replace("-", "_")
    aliases = {
        "preseed": "pre_seed",
        "pre_seed": "pre_seed",
        "angel": "pre_seed",
        "seed": "seed",
        "seriesa": "series_a",
        "series_a": "series_a",
        "seriesb": "series_b",
        "series_b": "series_b",
        "seriesc": "growth",
        "series_c": "growth",
        "growth": "growth",
        "late": "growth",
    }
    return aliases.get(cleaned, cleaned)


def _normalize_type(value: object) -> str:
    cleaned = str(value or "").lower().replace("-", "_").replace(" ", "_")
    aliases = {
        "venture": "vc",
        "venture_capital": "vc",
        "vc": "vc",
        "angel_investor": "angel",
        "angel": "angel",
        "angel_group": "angel_group",
        "accelerator": "accelerator",
        "incubator": "incubator",
        "family_office": "family_office",
        "corporate": "corporate",
        "corporate_vc": "corporate",
    }
    return aliases.get(cleaned, cleaned or "unknown")
