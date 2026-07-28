import { useCallback, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowRight, Filter, Globe2, Mail, Search, UsersRound } from "lucide-react";
import { api } from "../lib/api";
import { formatCurrency, scorePercent, titleize } from "../lib/utils";
import { InvestorType } from "../types";
import { Badge, Button, Input, Progress, Select } from "../components/ui";
import { EmptyState, ErrorState, Field, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

const investorTypes: InvestorType[] = ["vc", "angel", "angel_group", "accelerator", "incubator", "family_office", "corporate", "unknown"];

export function InvestorsPage() {
  const [q, setQ] = useState("");
  const [type, setType] = useState("");
  const [stage, setStage] = useState("");
  const [sector, setSector] = useState("");
  const [geography, setGeography] = useState("");
  const [minConfidence, setMinConfidence] = useState("");

  const load = useCallback(
    () =>
      api.investors.list({
        q: q || undefined,
        type: type || undefined,
        stage: stage || undefined,
        sector: sector || undefined,
        geography: geography || undefined,
        min_confidence: minConfidence ? Number(minConfidence) / 100 : undefined,
      }),
    [geography, minConfidence, q, sector, stage, type],
  );
  const { data, loading, error, refresh } = useResource(load);
  const investors = data ?? [];

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Investor knowledge graph"
        title="Filter, inspect, and prioritize potential funders."
        description="Review thesis, sectors, stages, geography, confidence, source coverage, and contact paths for every investor profile."
      />

      <Panel className="mb-6">
        <div className="grid gap-4 lg:grid-cols-[1.2fr_repeat(5,1fr)]">
          <Field label="Search">
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
              <Input className="pl-9" value={q} onChange={(event) => setQ(event.target.value)} placeholder="Name, thesis, domain" />
            </div>
          </Field>
          <Field label="Type">
            <Select value={type} onChange={(event) => setType(event.target.value)} placeholder="Any type" options={investorTypes.map((item) => ({ value: item, label: titleize(item) }))} />
          </Field>
          <Field label="Stage">
            <Input value={stage} onChange={(event) => setStage(event.target.value)} placeholder="Seed" />
          </Field>
          <Field label="Sector">
            <Input value={sector} onChange={(event) => setSector(event.target.value)} placeholder="AI" />
          </Field>
          <Field label="Geography">
            <Input value={geography} onChange={(event) => setGeography(event.target.value)} placeholder="US" />
          </Field>
          <Field label="Min confidence">
            <Input type="number" min="0" max="100" value={minConfidence} onChange={(event) => setMinConfidence(event.target.value)} placeholder="70" />
          </Field>
        </div>
      </Panel>

      {loading ? <LoadingState label="Loading investors" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}
      {!loading && !error && !investors.length ? (
        <EmptyState title="No investors match these filters" description="Run discovery and crawling jobs, or broaden the filters to see investor profiles." />
      ) : null}

      {!loading && !error && investors.length ? (
        <div className="grid gap-5 lg:grid-cols-2 2xl:grid-cols-3">
          {investors.map((investor) => (
            <Panel key={investor.id} interactive className="flex flex-col">
              <div className="flex items-start justify-between gap-4">
                <div>
                  <Badge variant="gold">{titleize(investor.investor_type)}</Badge>
                  <h3 className="mt-3 font-display text-2xl font-bold text-forest">{investor.name}</h3>
                  <p className="mt-2 line-clamp-3 text-sm leading-6 text-muted-foreground">{investor.description ?? investor.investment_thesis ?? "No description captured yet."}</p>
                </div>
                <div className="grid h-12 w-12 shrink-0 place-items-center rounded-2xl bg-sage text-forest">
                  <UsersRound className="h-6 w-6" />
                </div>
              </div>

              <div className="mt-4 flex flex-wrap gap-2">
                {investor.stages.slice(0, 3).map((item) => <Badge key={item} variant="sage">{titleize(item)}</Badge>)}
                {investor.sectors.slice(0, 4).map((item) => <Badge key={item} variant="outline">{item}</Badge>)}
              </div>

              <div className="mt-5 space-y-3 text-sm">
                <div className="flex justify-between gap-3">
                  <span className="text-muted-foreground">Check size</span>
                  <span className="font-semibold text-forest">
                    {formatCurrency(investor.check_size_min)} - {formatCurrency(investor.check_size_max)}
                  </span>
                </div>
                <div>
                  <div className="mb-2 flex justify-between">
                    <span className="text-muted-foreground">Confidence</span>
                    <span className="font-semibold text-forest">{scorePercent(investor.confidence_score)}%</span>
                  </div>
                  <Progress value={scorePercent(investor.confidence_score)} />
                </div>
              </div>

              <div className="mt-5 flex flex-wrap gap-2 text-sm text-muted-foreground">
                {investor.website ? <span className="flex items-center gap-1"><Globe2 className="h-4 w-4" /> {investor.domain ?? investor.website}</span> : null}
                {investor.public_email ? <span className="flex items-center gap-1"><Mail className="h-4 w-4" /> {investor.public_email}</span> : null}
              </div>

              <div className="mt-auto pt-5">
                <Link
                  to={`/investors/${investor.slug || investor.id}`}
                  className="inline-flex h-10 w-full items-center justify-center gap-2 rounded-2xl bg-primary px-4 text-sm font-semibold text-primary-foreground transition hover:bg-forest/90"
                >
                  View detail <ArrowRight className="h-4 w-4" />
                </Link>
              </div>
            </Panel>
          ))}
        </div>
      ) : null}

      <div className="mt-6 flex items-center gap-2 text-sm text-muted-foreground">
        <Filter className="h-4 w-4" />
        Filters are sent to the API so backend search, graph, and semantic indexes can do the heavy lifting.
      </div>
    </div>
  );
}
