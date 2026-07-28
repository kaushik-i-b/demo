import { FormEvent, useCallback, useMemo, useState } from "react";
import { Globe2, Play, Search } from "lucide-react";
import { api } from "../lib/api";
import type { DiscoveredDomain } from "../types";
import { Badge, Button, Input, Spinner, useToast } from "../components/ui";
import { EmptyState, ErrorState, Field, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

export function DiscoveryPage() {
  const { toast } = useToast();
  const [query, setQuery] = useState("");
  const [sectors, setSectors] = useState("AI, fintech");
  const [geographies, setGeographies] = useState("United States, Europe");
  const [lastQueries, setLastQueries] = useState<string[]>([]);
  const [running, setRunning] = useState(false);
  const load = useCallback(() => api.discovery.list({ query: query || undefined }), [query]);
  const { data, loading, error, refresh, setData } = useResource(load);
  const domains = data ?? [];

  const grouped = useMemo(() => {
    return domains.reduce<Record<string, DiscoveredDomain[]>>((acc, domain) => {
      acc[domain.query_used] = [...(acc[domain.query_used] ?? []), domain];
      return acc;
    }, {});
  }, [domains]);

  async function runDiscovery(event: FormEvent) {
    event.preventDefault();
    setRunning(true);
    try {
      const result = await api.discovery.run({
        sectors: sectors.split(",").map((item) => item.trim()).filter(Boolean),
        geographies: geographies.split(",").map((item) => item.trim()).filter(Boolean),
        limit: 25,
      });
      setLastQueries(result.queries);
      setData(result.domains);
      toast({ variant: "success", title: "Discovery started", description: result.job ? `Job ${result.job.status}` : "Domains returned from discovery." });
    } catch (err) {
      toast({ variant: "error", title: "Discovery failed", description: err instanceof Error ? err.message : "Unable to run discovery." });
    } finally {
      setRunning(false);
    }
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Discovery"
        title="Find investor domains from startup-relevant search intent."
        description="Run discovery queries, review source snippets, and turn promising domains into investor knowledge graph candidates."
      />

      <div className="grid gap-6 xl:grid-cols-[0.85fr_1.15fr]">
        <Panel>
          <h3 className="font-display text-2xl font-bold text-forest">Run discovery</h3>
          <form className="mt-5 space-y-4" onSubmit={runDiscovery}>
            <Field label="Sectors">
              <Input value={sectors} onChange={(event) => setSectors(event.target.value)} placeholder="AI, SaaS, fintech" />
            </Field>
            <Field label="Geographies">
              <Input value={geographies} onChange={(event) => setGeographies(event.target.value)} placeholder="US, Europe" />
            </Field>
            <Button type="submit" className="w-full" disabled={running}>
              {running ? <Spinner label="Running discovery" /> : <><Play className="h-4 w-4" /> Run discovery</>}
            </Button>
          </form>

          <div className="mt-6">
            <h4 className="font-semibold text-forest">Generated queries</h4>
            {lastQueries.length ? (
              <div className="mt-3 flex flex-wrap gap-2">
                {lastQueries.map((item) => (
                  <Badge key={item} variant="gold">{item}</Badge>
                ))}
              </div>
            ) : (
              <p className="mt-2 text-sm text-muted-foreground">Queries will appear here after a discovery run.</p>
            )}
          </div>
        </Panel>

        <Panel>
          <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h3 className="font-display text-2xl font-bold text-forest">Discovered domains</h3>
              <p className="text-sm text-muted-foreground">Filter by query text, domain, or snippet.</p>
            </div>
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
              <Input className="pl-9" value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Filter discovery" />
            </div>
          </div>

          {loading ? <LoadingState label="Loading discovered domains" /> : null}
          {error ? <ErrorState message={error} onRetry={refresh} /> : null}
          {!loading && !error && domains.length === 0 ? (
            <EmptyState title="No domains discovered yet" description="Run discovery or adjust your filters to review candidate investor websites." />
          ) : null}
          {!loading && !error && domains.length ? (
            <div className="space-y-5">
              {Object.entries(grouped).map(([queryUsed, items]) => (
                <div key={queryUsed} className="rounded-2xl bg-white/55 p-4">
                  <div className="mb-3 flex items-center gap-2">
                    <Globe2 className="h-4 w-4 text-gold" />
                    <p className="font-semibold text-forest">{queryUsed}</p>
                    <Badge variant="outline">{items.length} domains</Badge>
                  </div>
                  <div className="space-y-3">
                    {items.map((domain) => (
                      <a
                        key={domain.id}
                        href={domain.url}
                        target="_blank"
                        rel="noreferrer"
                        className="block rounded-2xl border border-border bg-white/70 p-4 transition hover:border-gold/60 hover:shadow-sm"
                      >
                        <div className="flex flex-wrap items-center gap-2">
                          <p className="font-semibold text-forest">{domain.domain}</p>
                          <Badge variant={domain.status === "pending" ? "gold" : "sage"}>{domain.status}</Badge>
                          <Badge variant="outline">{domain.source}</Badge>
                        </div>
                        <p className="mt-1 text-sm text-muted-foreground">{domain.title ?? domain.url}</p>
                        {domain.snippet ? <p className="mt-2 text-sm leading-6 text-foreground/78">{domain.snippet}</p> : null}
                      </a>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          ) : null}
        </Panel>
      </div>
    </div>
  );
}
