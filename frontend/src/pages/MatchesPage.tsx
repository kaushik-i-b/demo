import { useCallback, useState } from "react";
import { BrainCircuit, Play, Plus, Target } from "lucide-react";
import { api } from "../lib/api";
import { scorePercent, titleize } from "../lib/utils";
import { Badge, Button, Progress, Spinner, useToast } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

export function MatchesPage() {
  const { toast } = useToast();
  const [running, setRunning] = useState(false);
  const load = useCallback(() => api.matches.list(), []);
  const { data, loading, error, refresh, setData } = useResource(load);
  const matches = data ?? [];

  async function runMatching() {
    setRunning(true);
    try {
      const result = await api.matches.run();
      if (result.matches) setData(result.matches);
      toast({ variant: "success", title: "Matching started", description: result.job ? `Job status: ${result.job.status}` : "Match scores refreshed." });
    } catch (err) {
      toast({ variant: "error", title: "Matching failed", description: err instanceof Error ? err.message : "Unable to run matching." });
    } finally {
      setRunning(false);
    }
  }

  async function addToPipeline(investorId: string) {
    try {
      await api.pipeline.create({ investor_id: investorId, status: "prospect" });
      toast({ variant: "success", title: "Added to pipeline", description: "Investor is now in Prospect." });
    } catch (err) {
      toast({ variant: "error", title: "Could not add investor", description: err instanceof Error ? err.message : "Pipeline update failed." });
    }
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Explainable matching"
        title="Understand which investors fit and why."
        description="Each match blends thesis, stage, sector, geography, check size, portfolio similarity, and confidence signals into a founder-readable score."
        action={
          <Button variant="gold" onClick={runMatching} disabled={running}>
            {running ? <Spinner label="Running" /> : <><Play className="h-4 w-4" /> Run matching</>}
          </Button>
        }
      />

      {loading ? <LoadingState label="Loading matches" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}
      {!loading && !error && !matches.length ? (
        <EmptyState title="No scored matches yet" description="Complete your startup profile and run matching to receive ranked investor recommendations." action={<Button onClick={runMatching}>Run first match</Button>} />
      ) : null}

      {!loading && !error && matches.length ? (
        <div className="grid gap-5 xl:grid-cols-2">
          {matches.map((match) => {
            const investor = match.investor;
            return (
              <Panel key={match.id} interactive>
                <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                  <div>
                    <Badge variant="gold">Match score {scorePercent(match.score)}%</Badge>
                    <h3 className="mt-3 font-display text-3xl font-bold text-forest">{investor?.name ?? `Investor ${match.investor_id}`}</h3>
                    <p className="mt-2 text-sm leading-6 text-muted-foreground">{match.reasoning ?? investor?.investment_thesis ?? "No reasoning generated yet."}</p>
                  </div>
                  <div className="grid h-16 w-16 shrink-0 place-items-center rounded-3xl bg-forest text-gold">
                    <Target className="h-8 w-8" />
                  </div>
                </div>

                <div className="mt-5 space-y-3">
                  {Object.entries(match.score_breakdown ?? {}).map(([key, value]) => (
                    <div key={key}>
                      <div className="mb-2 flex justify-between text-sm">
                        <span className="font-semibold text-forest">{titleize(key)}</span>
                        <span className="text-muted-foreground">{scorePercent(value)}%</span>
                      </div>
                      <Progress value={scorePercent(value)} />
                    </div>
                  ))}
                  {!Object.keys(match.score_breakdown ?? {}).length ? (
                    <div className="rounded-2xl bg-sage/55 p-4 text-sm text-muted-foreground">Breakdown dimensions will appear when the matching service returns factor scores.</div>
                  ) : null}
                </div>

                <div className="mt-5 grid gap-4 md:grid-cols-2">
                  <div className="rounded-2xl bg-white/55 p-4">
                    <h4 className="font-semibold text-forest">Strengths</h4>
                    <ul className="mt-2 list-inside list-disc space-y-1 text-sm text-muted-foreground">
                      {((match.strengths ?? []).length ? match.strengths : ["Awaiting positive signal extraction."]).map((item) => <li key={item}>{item}</li>)}
                    </ul>
                  </div>
                  <div className="rounded-2xl bg-white/55 p-4">
                    <h4 className="font-semibold text-forest">Watch-outs</h4>
                    <ul className="mt-2 list-inside list-disc space-y-1 text-sm text-muted-foreground">
                      {((match.weaknesses ?? []).length ? match.weaknesses : ["No concerns captured yet."]).map((item) => <li key={item}>{item}</li>)}
                    </ul>
                  </div>
                </div>

                <div className="mt-5 rounded-2xl bg-gold/12 p-4">
                  <h4 className="flex items-center gap-2 font-semibold text-forest"><BrainCircuit className="h-4 w-4" /> Recommended next steps</h4>
                  <div className="mt-2 flex flex-wrap gap-2">
                    {((match.recommendations ?? []).length ? match.recommendations : ["Add to pipeline", "Review thesis", "Generate outreach"]).map((item) => (
                      <Badge key={item} variant="outline">{item}</Badge>
                    ))}
                  </div>
                </div>

                <Button className="mt-5 w-full" onClick={() => addToPipeline(match.investor_id)}>
                  <Plus className="h-4 w-4" /> Add to prospect pipeline
                </Button>
              </Panel>
            );
          })}
        </div>
      ) : null}
    </div>
  );
}
