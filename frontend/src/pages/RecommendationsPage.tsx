import { useCallback, useMemo, useState } from "react";
import { CheckCircle2, Lightbulb, Sparkles } from "lucide-react";
import { api } from "../lib/api";
import { scorePercent, titleize } from "../lib/utils";
import { Badge, Button, Progress, Select, useToast } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

export function RecommendationsPage() {
  const { toast } = useToast();
  const [category, setCategory] = useState("");
  const [includeDismissed, setIncludeDismissed] = useState(false);
  const load = useCallback(() => api.recommendations.list({ category: category || undefined, include_dismissed: includeDismissed }), [category, includeDismissed]);
  const { data, loading, error, refresh, setData } = useResource(load);
  const recommendations = data ?? [];
  const categories = useMemo(() => Array.from(new Set(recommendations.map((item) => item.category))).sort(), [recommendations]);

  async function dismiss(id: string) {
    try {
      await api.recommendations.dismiss(id);
      setData(recommendations.map((item) => (item.id === id ? { ...item, is_dismissed: true } : item)));
      toast({ variant: "success", title: "Recommendation dismissed", description: "It can be shown again by including dismissed items." });
    } catch (err) {
      toast({ variant: "error", title: "Dismiss failed", description: err instanceof Error ? err.message : "Unable to dismiss recommendation." });
    }
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Recommendations"
        title="Prioritized fundraising moves with explainable reasons."
        description="Recommendations connect startup gaps, investor evidence, pipeline movement, and outreach timing into actionable next steps."
      />

      <Panel className="mb-6">
        <div className="grid gap-4 md:grid-cols-[1fr_auto] md:items-end">
          <div>
            <label className="text-sm font-semibold text-forest">Category</label>
            <Select className="mt-2" value={category} onChange={(event) => setCategory(event.target.value)} placeholder="All categories" options={categories.map((item) => ({ value: item, label: titleize(item) }))} />
          </div>
          <Button variant={includeDismissed ? "gold" : "outline"} onClick={() => setIncludeDismissed((value) => !value)}>
            {includeDismissed ? "Showing dismissed" : "Include dismissed"}
          </Button>
        </div>
      </Panel>

      {loading ? <LoadingState label="Loading recommendations" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}
      {!loading && !error && !recommendations.length ? (
        <EmptyState title="No recommendations yet" description="Run matching, update your startup profile, and move investors through the pipeline to generate next-best actions." />
      ) : null}

      {!loading && !error && recommendations.length ? (
        <div className="grid gap-5 lg:grid-cols-2">
          {recommendations.map((recommendation) => (
            <Panel key={recommendation.id} interactive className={recommendation.is_dismissed ? "opacity-65" : ""}>
              <div className="flex items-start gap-4">
                <div className="grid h-12 w-12 shrink-0 place-items-center rounded-2xl bg-gold/18 text-forest">
                  <Lightbulb className="h-6 w-6" />
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <Badge variant="gold">{titleize(recommendation.category)}</Badge>
                    {recommendation.is_dismissed ? <Badge variant="outline">Dismissed</Badge> : null}
                    {recommendation.related_investor ? <Badge variant="sage">{recommendation.related_investor.name}</Badge> : null}
                  </div>
                  <h3 className="mt-3 font-display text-2xl font-bold text-forest">{recommendation.title}</h3>
                  <p className="mt-2 whitespace-pre-wrap text-sm leading-7 text-muted-foreground">{recommendation.explanation}</p>
                </div>
              </div>

              <div className="mt-5">
                <div className="mb-2 flex justify-between text-sm">
                  <span className="font-semibold text-forest">Priority</span>
                  <span className="text-muted-foreground">{scorePercent(recommendation.priority)}%</span>
                </div>
                <Progress value={scorePercent(recommendation.priority)} />
              </div>

              {recommendation.metadata && Object.keys(recommendation.metadata).length ? (
                <div className="mt-5 rounded-2xl bg-white/55 p-4">
                  <h4 className="flex items-center gap-2 font-semibold text-forest"><Sparkles className="h-4 w-4" /> Evidence metadata</h4>
                  <div className="mt-2 grid gap-2 text-sm text-muted-foreground">
                    {Object.entries(recommendation.metadata).map(([key, value]) => (
                      <p key={key}><span className="font-semibold text-forest">{titleize(key)}:</span> {Array.isArray(value) ? value.join(", ") : String(value)}</p>
                    ))}
                  </div>
                </div>
              ) : null}

              {!recommendation.is_dismissed ? (
                <Button variant="outline" className="mt-5" onClick={() => dismiss(recommendation.id)}>
                  <CheckCircle2 className="h-4 w-4" /> Mark reviewed
                </Button>
              ) : null}
            </Panel>
          ))}
        </div>
      ) : null}
    </div>
  );
}
