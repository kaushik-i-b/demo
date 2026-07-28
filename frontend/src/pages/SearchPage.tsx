import { FormEvent, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowUpRight, Search } from "lucide-react";
import { api } from "../lib/api";
import { scorePercent, titleize } from "../lib/utils";
import type { SearchResult } from "../types";
import { Badge, Button, Input, Progress, Select, Spinner, useToast } from "../components/ui";
import { EmptyState, Field, PageHeader, Panel } from "./pageUtils";

const resultTypes = ["investor", "partner", "portfolio", "recommendation", "activity", "startup"];

export function SearchPage() {
  const { toast } = useToast();
  const [q, setQ] = useState("");
  const [type, setType] = useState("");
  const [loading, setLoading] = useState(false);
  const [results, setResults] = useState<SearchResult[]>([]);
  const [searched, setSearched] = useState(false);

  async function search(event: FormEvent) {
    event.preventDefault();
    if (!q.trim()) return;
    setLoading(true);
    setSearched(true);
    try {
      setResults(await api.search.query(q, { type: type || undefined, limit: 25 }));
    } catch (err) {
      toast({ variant: "error", title: "Search failed", description: err instanceof Error ? err.message : "Unable to search." });
    } finally {
      setLoading(false);
    }
  }

  function routeFor(result: SearchResult) {
    if (result.url) return result.url;
    if (result.type === "investor") return `/investors/${result.id}`;
    if (result.type === "activity") return "/pipeline";
    if (result.type === "recommendation") return "/recommendations";
    if (result.type === "startup") return "/startup";
    return "/investors";
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Semantic search"
        title="Search across the fundraising knowledge graph."
        description="Ask for investor thesis cues, portfolio patterns, partner expertise, recommendations, CRM context, or startup profile details."
      />

      <Panel>
        <form className="grid gap-4 lg:grid-cols-[1.4fr_0.5fr_auto]" onSubmit={search}>
          <Field label="Query">
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
              <Input className="pl-9" value={q} onChange={(event) => setQ(event.target.value)} placeholder="Investors backing AI dev tools in Europe" />
            </div>
          </Field>
          <Field label="Type">
            <Select value={type} onChange={(event) => setType(event.target.value)} placeholder="All types" options={resultTypes.map((item) => ({ value: item, label: titleize(item) }))} />
          </Field>
          <Button type="submit" className="self-end" disabled={loading}>
            {loading ? <Spinner label="Searching" /> : "Search"}
          </Button>
        </form>
      </Panel>

      <div className="mt-6">
        {!searched ? (
          <EmptyState title="Start a semantic search" description="Use natural language to retrieve the most relevant investor, portfolio, partner, and CRM records." />
        ) : null}
        {searched && !loading && !results.length ? (
          <EmptyState title="No results found" description="Try a broader query, remove the type filter, or run discovery and matching to enrich the graph." />
        ) : null}
        {results.length ? (
          <div className="space-y-4">
            {results.map((result) => (
              <Panel key={`${result.type}-${result.id}`} interactive>
                <div className="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge variant="gold">{titleize(result.type)}</Badge>
                      {result.score !== undefined ? <Badge variant="outline">{scorePercent(result.score)}% relevance</Badge> : null}
                    </div>
                    <h3 className="mt-3 font-display text-2xl font-bold text-forest">{result.title}</h3>
                    {result.subtitle ? <p className="mt-1 text-sm font-semibold text-gold">{result.subtitle}</p> : null}
                    {result.snippet ? <p className="mt-2 text-sm leading-6 text-muted-foreground">{result.snippet}</p> : null}
                    {result.score !== undefined ? <Progress className="mt-4 max-w-md" value={scorePercent(result.score)} /> : null}
                  </div>
                  <Link to={routeFor(result)} className="inline-flex items-center gap-2 rounded-2xl border border-border bg-white/60 px-4 py-2 text-sm font-semibold text-forest transition hover:border-gold">
                    Open <ArrowUpRight className="h-4 w-4" />
                  </Link>
                </div>
              </Panel>
            ))}
          </div>
        ) : null}
      </div>
    </div>
  );
}
