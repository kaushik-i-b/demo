import { useCallback, useEffect, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { Ban, ExternalLink, Pause, Play, RefreshCw, SkipForward, Square, Star, XCircle } from "lucide-react";
import { api } from "../lib/api";
import { connectSourcingSocket } from "../lib/sourcingSocket";
import { formatDate, scorePercent, titleize } from "../lib/utils";
import type { SourcingEvent, SourcingJob, SourcingResult } from "../types";
import { Badge, Button, Input, Progress, Spinner, useToast } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel } from "./pageUtils";

function counterEntries(job: SourcingJob | null): Array<[string, number]> {
  return Object.entries(job?.counters ?? {})
    .filter((entry): entry is [string, number] => typeof entry[1] === "number")
    .sort(([a], [b]) => a.localeCompare(b));
}

function jobProgress(job: SourcingJob | null): number {
  if (!job) return 0;
  if (typeof job.progress === "number") return scorePercent(job.progress);
  const total = job.counters?.domains_total ?? 0;
  const processed = job.counters?.domains_processed ?? 0;
  return total ? Math.round((processed / total) * 100) : 0;
}

export function SourcingProgressPage() {
  const { jobId } = useParams();
  const { toast } = useToast();
  const [job, setJob] = useState<SourcingJob | null>(null);
  const [events, setEvents] = useState<SourcingEvent[]>([]);
  const [results, setResults] = useState<SourcingResult[]>([]);
  const [domain, setDomain] = useState("");
  const [reason, setReason] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState<string | null>(null);
  const [socketState, setSocketState] = useState("connecting");

  const load = useCallback(async (showLoading = true) => {
    if (!jobId) return;
    if (showLoading) setLoading(true);
    setError("");
    try {
      const [loadedJob, loadedEvents, loadedResults] = await Promise.all([
        api.sourcing.getJob(jobId),
        api.sourcing.events(jobId),
        api.sourcing.results(jobId),
      ]);
      setJob(loadedJob);
      setEvents(loadedEvents);
      setResults(loadedResults);
      setDomain((current) => current || loadedJob.current_domain || "");
    } catch (err) {
      const message = err instanceof Error ? err.message : "Could not load sourcing progress.";
      // Keep showing the last good snapshot during rate-limit / transient poll failures.
      if (showLoading) {
        setError(message.includes("Rate limit") ? "Too many refreshes — wait a moment and retry." : message);
      }
    } finally {
      if (showLoading) setLoading(false);
    }
  }, [jobId]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    if (!jobId) return undefined;
    let debounceTimer: ReturnType<typeof setTimeout> | null = null;
    const socket = connectSourcingSocket(jobId, {
      onOpen: () => setSocketState("live"),
      onClose: () => setSocketState("reconnecting"),
      onError: () => setSocketState("reconnecting"),
      onMessage: () => {
        if (debounceTimer) window.clearTimeout(debounceTimer);
        debounceTimer = window.setTimeout(() => {
          void load(false);
        }, 1500);
      },
    });
    return () => {
      if (debounceTimer) window.clearTimeout(debounceTimer);
      socket.close();
    };
  }, [jobId, load]);

  const progress = jobProgress(job);
  const canPause = job?.status === "running";
  const canResume = job?.status === "paused";
  const canStart = job?.status === "planned" || job?.status === "pending";
  const canCancel = job?.status === "running" || job?.status === "paused" || job?.status === "pending" || job?.status === "planned";
  const sortedEvents = useMemo(() => [...events].sort((a, b) => String(b.created_at ?? "").localeCompare(String(a.created_at ?? ""))), [events]);

  async function control(action: "start" | "pause" | "resume" | "cancel") {
    if (!jobId) return;
    if (action === "start") {
      const confirmed = window.confirm("Start sourcing now? Websites may be crawled after this confirmation.");
      if (!confirmed) return;
    }
    if (action === "cancel") {
      const confirmed = window.confirm("Cancel this sourcing job?");
      if (!confirmed) return;
    }
    setBusy(action);
    try {
      const nextJob = await api.sourcing[action](jobId);
      setJob(nextJob);
      toast({ variant: "success", title: `Sourcing ${action}`, description: `Job is now ${titleize(nextJob.status)}.` });
      await load(false);
    } catch (err) {
      toast({ variant: "error", title: "Job action failed", description: err instanceof Error ? err.message : "Unable to update sourcing job." });
    } finally {
      setBusy(null);
    }
  }

  async function domainAction(action: "exclude" | "skip") {
    if (!jobId || !domain.trim()) {
      toast({ variant: "info", title: "Domain required", description: "Enter the current or target domain first." });
      return;
    }
    setBusy(action);
    try {
      const nextJob = action === "exclude"
        ? await api.sourcing.excludeDomain(jobId, { domain: domain.trim(), reason: reason || undefined })
        : await api.sourcing.skipDomain(jobId, { domain: domain.trim(), reason: reason || undefined });
      setJob(nextJob);
      setReason("");
      toast({ variant: "success", title: action === "exclude" ? "Domain excluded" : "Domain skipped", description: `${domain.trim()} was sent to the sourcing worker.` });
      await load(false);
    } catch (err) {
      toast({ variant: "error", title: "Domain action failed", description: err instanceof Error ? err.message : "Unable to update domain handling." });
    } finally {
      setBusy(null);
    }
  }

  async function updateResult(result: SourcingResult, status: "viewed" | "shortlisted" | "excluded") {
    setBusy(`${status}-${result.id}`);
    try {
      const updated = await api.sourcing.updateResult(result.id, { status });
      setResults((current) => current.map((item) => (item.id === result.id ? updated : item)));
      if (status === "viewed" && result.website) window.open(result.website, "_blank", "noopener,noreferrer");
      toast({ variant: "success", title: `Result ${status}`, description: `${result.name} was updated.` });
    } catch (err) {
      toast({ variant: "error", title: "Result update failed", description: err instanceof Error ? err.message : "Unable to update sourcing result." });
    } finally {
      setBusy(null);
    }
  }

  if (loading) return <LoadingState label="Loading live sourcing" />;
  if (error) return <ErrorState message={error} onRetry={() => load()} />;

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Live sourcing"
        title={job?.search_profile?.name ? `Sourcing: ${job.search_profile.name}` : "Sourcing progress"}
        description="Track crawl progress, verification, and investor evidence as real results arrive from the sourcing job."
        action={
          <div className="flex flex-wrap gap-2">
            {job?.status === "planned" || job?.status === "pending" ? (
              <Link to={`/sourcing/${job.id}/plan`}>
                <Button variant="outline">Review plan</Button>
              </Link>
            ) : null}
            {canStart ? <Button variant="gold" onClick={() => control("start")} disabled={busy === "start"}>{busy === "start" ? <Spinner label="Starting" /> : <><Play className="h-4 w-4" /> Start Sourcing</>}</Button> : null}
            {canPause ? <Button variant="outline" onClick={() => control("pause")} disabled={busy === "pause"}>{busy === "pause" ? <Spinner label="Pausing" /> : <><Pause className="h-4 w-4" /> Pause</>}</Button> : null}
            {canResume ? <Button variant="gold" onClick={() => control("resume")} disabled={busy === "resume"}>{busy === "resume" ? <Spinner label="Resuming" /> : <><Play className="h-4 w-4" /> Resume</>}</Button> : null}
            {canCancel ? <Button variant="destructive" onClick={() => control("cancel")} disabled={busy === "cancel"}>{busy === "cancel" ? <Spinner label="Cancelling" /> : <><Square className="h-4 w-4" /> Cancel</>}</Button> : null}
          </div>
        }
      />

      <div className="grid gap-6 xl:grid-cols-[0.95fr_1.05fr]">
        <Panel>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="gold">{job?.status ? titleize(job.status) : "Unknown"}</Badge>
              {job?.phase ? <Badge variant="sage">{titleize(String(job.phase))}</Badge> : null}
              <Badge variant={socketState === "live" ? "sage" : "outline"}>{socketState}</Badge>
            </div>
            <Button variant="ghost" onClick={() => load(false)}>
              <RefreshCw className="h-4 w-4" /> Refresh
            </Button>
          </div>

          <div className="mt-5">
            <div className="mb-2 flex items-center justify-between text-sm">
              <span className="font-semibold text-forest">Progress</span>
              <span className="text-muted-foreground">{progress}%</span>
            </div>
            <Progress value={progress} className="h-3" />
          </div>

          <div className="mt-5 rounded-2xl bg-white/55 p-4">
            <p className="text-xs font-bold uppercase tracking-[0.18em] text-gold">Current website</p>
            <p className="mt-1 font-semibold text-forest">{job?.current_url ?? job?.current_domain ?? "Waiting for the next domain"}</p>
          </div>

          <div className="mt-5 grid gap-3 sm:grid-cols-2">
            {counterEntries(job).length ? counterEntries(job).map(([label, value]) => (
              <div key={label} className="rounded-2xl bg-sage/55 p-4">
                <p className="text-xs font-bold uppercase tracking-[0.16em] text-gold">{titleize(label)}</p>
                <p className="mt-1 font-display text-2xl font-bold text-forest">{value}</p>
              </div>
            )) : <p className="text-sm text-muted-foreground">Counters will appear once the job reports crawl activity.</p>}
          </div>
        </Panel>

        <Panel>
          <h3 className="font-display text-2xl font-bold text-forest">Domain controls</h3>
          <p className="mt-1 text-sm text-muted-foreground">Exclude a noisy domain from this job, or skip the current domain without adding a broader exclusion.</p>
          <div className="mt-5 grid gap-3 md:grid-cols-[1fr_1fr_auto]">
            <Input value={domain} onChange={(event) => setDomain(event.target.value)} placeholder="domain.com" />
            <Input value={reason} onChange={(event) => setReason(event.target.value)} placeholder="Reason" />
            <div className="flex gap-2">
              <Button variant="outline" onClick={() => domainAction("skip")} disabled={busy === "skip"}>
                <SkipForward className="h-4 w-4" /> Skip
              </Button>
              <Button variant="destructive" onClick={() => domainAction("exclude")} disabled={busy === "exclude"}>
                <Ban className="h-4 w-4" /> Exclude
              </Button>
            </div>
          </div>

          <h3 className="mt-8 font-display text-2xl font-bold text-forest">Timeline</h3>
          <div className="mt-4 max-h-80 space-y-3 overflow-y-auto pr-1">
            {sortedEvents.length ? sortedEvents.map((event) => (
              <div key={event.id} className="rounded-2xl bg-white/55 p-4">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge variant="outline">{titleize(String(event.event_type))}</Badge>
                  <span className="text-xs text-muted-foreground">{formatDate(event.created_at)}</span>
                </div>
                <p className="mt-2 text-sm text-forest">{event.message || event.title || event.url || event.domain || "Sourcing event received."}</p>
              </div>
            )) : <EmptyState title="No events yet" description="The timeline will populate with real worker events after sourcing starts." />}
          </div>
        </Panel>
      </div>

      <Panel className="mt-6">
        <h3 className="font-display text-2xl font-bold text-forest">Progressive results</h3>
        {!results.length ? (
          <div className="mt-4">
            <EmptyState title="No investor results yet" description="Verified investor discoveries will appear here as the sourcing worker returns real data." />
          </div>
        ) : (
          <div className="mt-5 grid gap-5 xl:grid-cols-2">
            {results.map((result) => (
              <div key={result.id} className="rounded-3xl border border-white/70 bg-white/58 p-5">
                <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                  <div>
                    <div className="flex flex-wrap gap-2">
                      <Badge variant="gold">Score {scorePercent(result.score)}%</Badge>
                      <Badge variant="sage">Confidence {scorePercent(result.confidence)}%</Badge>
                      {result.status ? <Badge variant="outline">{titleize(result.status)}</Badge> : null}
                    </div>
                    <h4 className="mt-3 font-display text-2xl font-bold text-forest">{result.name}</h4>
                    <p className="mt-2 text-sm leading-6 text-muted-foreground">{result.reason || "No match reason returned yet."}</p>
                  </div>
                  {result.verification ? <Badge variant="outline">{result.verification}</Badge> : null}
                </div>

                <div className="mt-4 grid gap-4 md:grid-cols-2">
                  <div className="rounded-2xl bg-sage/45 p-4">
                    <p className="font-semibold text-forest">Evidence</p>
                    <ul className="mt-2 list-inside list-disc space-y-1 text-sm text-muted-foreground">
                      {(result.evidence ?? []).length ? (result.evidence ?? []).map((item) => <li key={item}>{item}</li>) : <li>No evidence snippets returned.</li>}
                    </ul>
                  </div>
                  <div className="rounded-2xl bg-white/55 p-4">
                    <p className="font-semibold text-forest">Sources</p>
                    <ul className="mt-2 list-inside list-disc space-y-1 text-sm text-muted-foreground">
                      {(result.sources ?? []).length ? (result.sources ?? []).map((item) => (
                        <li key={item}>
                          {item.startsWith("http") ? (
                            <a href={item} target="_blank" rel="noreferrer" className="underline decoration-gold/60 underline-offset-2 hover:text-forest">
                              {item}
                            </a>
                          ) : item}
                        </li>
                      )) : <li>No sources returned.</li>}
                    </ul>
                  </div>
                </div>

                <div className="mt-5 flex flex-wrap gap-2">
                  <Button variant="outline" onClick={() => updateResult(result, "viewed")} disabled={busy === `viewed-${result.id}`}>
                    <ExternalLink className="h-4 w-4" /> View
                  </Button>
                  <Button onClick={() => updateResult(result, "shortlisted")} disabled={busy === `shortlisted-${result.id}`}>
                    <Star className="h-4 w-4" /> Shortlist
                  </Button>
                  <Button variant="destructive" onClick={() => updateResult(result, "excluded")} disabled={busy === `excluded-${result.id}`}>
                    <XCircle className="h-4 w-4" /> Exclude
                  </Button>
                </div>
              </div>
            ))}
          </div>
        )}
      </Panel>
    </div>
  );
}
