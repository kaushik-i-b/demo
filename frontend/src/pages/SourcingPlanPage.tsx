import { useCallback, useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { CheckCircle2, Pencil, Play, Save } from "lucide-react";
import { api } from "../lib/api";
import { titleize } from "../lib/utils";
import type { SearchProfile, SourcingJob, SourcingPlan, SourcingPlanQuery, SourcingPlanRule, SourcingPlanSource } from "../types";
import { Badge, Button, Spinner, useToast } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel } from "./pageUtils";

function textFromQuery(item: string | SourcingPlanQuery): string {
  return typeof item === "string" ? item : item.query;
}

function textFromSource(item: string | SourcingPlanSource): string {
  if (typeof item === "string") return item;
  return [item.name, item.type, item.url].filter(Boolean).join(" - ");
}

function textFromRule(item: string | SourcingPlanRule): string {
  if (typeof item === "string") return item;
  return item.label || item.description || [item.type, String(item.value ?? "")].filter(Boolean).join(": ");
}

function estimateRows(estimates: SourcingPlan["estimates"]): Array<[string, string]> {
  if (!estimates) return [];
  if (Array.isArray(estimates)) {
    return estimates.flatMap((estimate, index) =>
      Object.entries(estimate).map(([key, value]) => [`${estimate.label ?? `Estimate ${index + 1}`} ${titleize(key)}`, String(value)]),
    );
  }
  return Object.entries(estimates).map(([key, value]) => [titleize(key), String(value)]);
}

function loadCachedPlan(jobId: string): SourcingPlan | null {
  const raw = window.sessionStorage.getItem(`sourcing_plan_${jobId}`);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as SourcingPlan;
  } catch {
    return null;
  }
}

export function SourcingPlanPage() {
  const { jobId } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const { toast } = useToast();
  const routeState = location.state as { plan?: SourcingPlan; job?: SourcingJob } | null;
  const [job, setJob] = useState<SourcingJob | null>(routeState?.job ?? null);
  const [plan, setPlan] = useState<SourcingPlan | null>(routeState?.plan ?? (jobId ? loadCachedPlan(jobId) : null));
  const [loading, setLoading] = useState(Boolean(jobId) && !routeState?.job);
  const [error, setError] = useState("");
  const [starting, setStarting] = useState(false);
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    if (!jobId) return;
    setLoading(true);
    setError("");
    try {
      const loadedJob = await api.sourcing.getJob(jobId);
      setJob(loadedJob);
      const nextPlan = loadedJob.plan ?? plan ?? loadCachedPlan(jobId);
      setPlan(nextPlan);
      if (nextPlan) {
        window.sessionStorage.setItem(`sourcing_plan_${jobId}`, JSON.stringify(nextPlan));
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load sourcing plan.");
    } finally {
      setLoading(false);
    }
  }, [jobId]);

  useEffect(() => {
    void load();
  }, [load]);

  async function saveSearch() {
    const profile = plan?.search_profile as SearchProfile | undefined;
    if (!profile) {
      toast({ variant: "info", title: "No embedded search", description: "This plan references an existing search profile." });
      return;
    }
    setSaving(true);
    try {
      const saved = profile.id ? await api.searchProfiles.update(profile.id, profile) : await api.searchProfiles.create(profile);
      toast({ variant: "success", title: "Search saved", description: `${saved.name} is stored in saved searches.` });
    } catch (err) {
      toast({ variant: "error", title: "Save failed", description: err instanceof Error ? err.message : "Unable to save search profile." });
    } finally {
      setSaving(false);
    }
  }

  async function startSourcing() {
    if (!jobId) return;
    const confirmed = window.confirm("Start sourcing now? This is the first point where websites may be crawled.");
    if (!confirmed) return;
    setStarting(true);
    try {
      const started = await api.sourcing.start(jobId);
      toast({ variant: "success", title: "Sourcing started", description: "Live progress is now available." });
      navigate(`/sourcing/${started.id}`);
    } catch (err) {
      toast({ variant: "error", title: "Could not start sourcing", description: err instanceof Error ? err.message : "Start request failed." });
    } finally {
      setStarting(false);
    }
  }

  const queries = plan?.queries ?? [];
  const sources = plan?.sources ?? [];
  const excludes = plan?.excludes ?? [];
  const rules = plan?.rules ?? [];
  const profileId = job?.search_profile_id ?? plan?.search_profile_id ?? plan?.search_profile?.id;

  if (loading) return <LoadingState label="Loading sourcing plan" />;
  if (error) return <ErrorState message={error} onRetry={load} />;

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Plan review"
        title="Review your sourcing plan. Nothing has been crawled yet."
        description="Confirm the queries, sources, exclusions, and guardrails before starting investor sourcing."
        action={
          <div className="flex flex-wrap gap-2">
            {profileId ? (
              <Link to={`/searches/${profileId}`}>
                <Button variant="outline">
                  <Pencil className="h-4 w-4" /> Edit Search
                </Button>
              </Link>
            ) : null}
            <Button variant="outline" onClick={saveSearch} disabled={saving}>
              {saving ? <Spinner label="Saving" /> : <><Save className="h-4 w-4" /> Save Search</>}
            </Button>
            <Button variant="gold" onClick={startSourcing} disabled={starting || job?.status === "running" || job?.status === "completed"}>
              {starting ? <Spinner label="Starting" /> : <><Play className="h-4 w-4" /> START SOURCING</>}
            </Button>
          </div>
        }
      />

      {!plan ? (
        <EmptyState
          title="No plan returned yet"
          description="Preview a saved search to generate queries, estimates, sources, exclusion rules, and crawl limits before sourcing begins."
          action={<Link to="/searches"><Button>Open saved searches</Button></Link>}
        />
      ) : (
        <div className="grid gap-6 xl:grid-cols-[1.1fr_0.9fr]">
          <Panel>
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="gold">{job?.status ? titleize(job.status) : "Plan"}</Badge>
              {job?.phase ? <Badge variant="sage">{titleize(String(job.phase))}</Badge> : null}
            </div>
            <h3 className="mt-4 font-display text-3xl font-bold text-forest">Generated sourcing queries</h3>
            {plan.summary ? <p className="mt-2 text-sm leading-6 text-muted-foreground">{plan.summary}</p> : null}
            <div className="mt-5 space-y-3">
              {queries.length ? queries.map((query, index) => (
                <div key={`${textFromQuery(query)}-${index}`} className="rounded-2xl bg-white/60 p-4">
                  <p className="text-xs font-bold uppercase tracking-[0.18em] text-gold">Query {index + 1}</p>
                  <p className="mt-1 font-semibold text-forest">{textFromQuery(query)}</p>
                </div>
              )) : <EmptyState title="No queries" description="The backend plan response did not include query strings for this profile." />}
            </div>
          </Panel>

          <div className="space-y-6">
            <Panel>
              <h3 className="font-display text-2xl font-bold text-forest">Estimates</h3>
              <div className="mt-4 grid gap-3 sm:grid-cols-2">
                {estimateRows(plan.estimates).length ? estimateRows(plan.estimates).map(([label, value]) => (
                  <div key={label} className="rounded-2xl bg-sage/55 p-4">
                    <p className="text-xs font-bold uppercase tracking-[0.16em] text-gold">{label}</p>
                    <p className="mt-1 font-display text-2xl font-bold text-forest">{value}</p>
                  </div>
                )) : <p className="text-sm text-muted-foreground">No estimate data was returned for this plan.</p>}
              </div>
            </Panel>

            <Panel>
              <h3 className="font-display text-2xl font-bold text-forest">Sources</h3>
              <ul className="mt-4 space-y-2 text-sm text-muted-foreground">
                {sources.length ? sources.map((source, index) => (
                  <li key={`${textFromSource(source)}-${index}`} className="flex gap-2 rounded-2xl bg-white/55 p-3">
                    <CheckCircle2 className="mt-0.5 h-4 w-4 text-forest" /> {textFromSource(source)}
                  </li>
                )) : <li>No sources returned.</li>}
              </ul>
            </Panel>
          </div>

          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">Excludes</h3>
            <div className="mt-4 flex flex-wrap gap-2">
              {excludes.length ? excludes.map((item) => <Badge key={item} variant="outline">{item}</Badge>) : <p className="text-sm text-muted-foreground">No excludes returned.</p>}
            </div>
          </Panel>

          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">Rules and guardrails</h3>
            <ul className="mt-4 space-y-2 text-sm text-muted-foreground">
              {rules.length ? rules.map((rule, index) => (
                <li key={`${textFromRule(rule)}-${index}`} className="rounded-2xl bg-white/55 p-3">{textFromRule(rule)}</li>
              )) : <li>No crawl rules returned.</li>}
            </ul>
          </Panel>
        </div>
      )}
    </div>
  );
}
