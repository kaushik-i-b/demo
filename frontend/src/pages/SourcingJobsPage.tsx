import { useCallback } from "react";
import { Link } from "react-router-dom";
import { Compass, Play, Plus, RefreshCw } from "lucide-react";
import { api } from "../lib/api";
import { formatDate, titleize } from "../lib/utils";
import type { SourcingJob } from "../types";
import { Badge, Button, Progress } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

function jobHref(job: SourcingJob): string {
  if (job.status === "planned" || job.status === "pending") {
    return `/sourcing/${job.id}/plan`;
  }
  return `/sourcing/${job.id}`;
}

function jobProgress(job: SourcingJob): number {
  if (typeof job.progress === "number") {
    return job.progress <= 1 ? Math.round(job.progress * 100) : Math.round(job.progress);
  }
  const total = job.counters?.domains_total ?? 0;
  const processed = job.counters?.domains_processed ?? 0;
  return total ? Math.round((processed / total) * 100) : 0;
}

export function SourcingJobsPage() {
  const load = useCallback(() => api.sourcing.listJobs(), []);
  const { data, loading, error, refresh } = useResource(load);
  const jobs = data ?? [];

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Live sourcing"
        title="Investor sourcing jobs."
        description="Review plans, start crawls, and track progressive investor results. Searches define criteria; sourcing runs the discovery."
        action={
          <div className="flex flex-wrap gap-2">
            <Button variant="outline" onClick={refresh}>
              <RefreshCw className="h-4 w-4" /> Refresh
            </Button>
            <Link to="/searches/new">
              <Button variant="gold">
                <Plus className="h-4 w-4" /> New search & plan
              </Button>
            </Link>
          </div>
        }
      />

      {loading ? <LoadingState label="Loading sourcing jobs" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}

      {!loading && !error && !jobs.length ? (
        <EmptyState
          title="No sourcing jobs yet"
          description="Create a saved search, preview the plan, then start sourcing to crawl and match investors."
          action={
            <Link to="/searches">
              <Button>
                <Compass className="h-4 w-4" /> Open searches
              </Button>
            </Link>
          }
        />
      ) : null}

      {!loading && !error && jobs.length ? (
        <div className="grid gap-5 xl:grid-cols-2">
          {jobs.map((job) => {
            const progress = jobProgress(job);
            const href = jobHref(job);
            return (
              <Panel key={job.id} interactive>
                <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge variant="gold">{titleize(job.status)}</Badge>
                      {job.phase ? <Badge variant="sage">{titleize(String(job.phase))}</Badge> : null}
                    </div>
                    <h3 className="mt-3 font-display text-2xl font-bold text-forest">
                      {job.search_profile?.name ?? `Sourcing job`}
                    </h3>
                    <p className="mt-2 text-sm text-muted-foreground">
                      {job.current_domain
                        ? `Current: ${job.current_domain}`
                        : job.completed_at
                          ? `Completed ${formatDate(job.completed_at)}`
                          : job.started_at
                            ? `Started ${formatDate(job.started_at)}`
                            : `Created ${formatDate(job.created_at)}`}
                    </p>
                  </div>
                  <div className="grid h-14 w-14 shrink-0 place-items-center rounded-3xl bg-sage text-forest">
                    <Compass className="h-7 w-7" />
                  </div>
                </div>

                <div className="mt-5 grid gap-3 sm:grid-cols-3">
                  <div className="rounded-2xl bg-white/55 p-3">
                    <p className="text-xs font-bold uppercase tracking-[0.14em] text-gold">Domains</p>
                    <p className="mt-1 font-display text-xl font-bold text-forest">
                      {job.counters?.domains_processed ?? 0}/{job.counters?.domains_total ?? 0}
                    </p>
                  </div>
                  <div className="rounded-2xl bg-white/55 p-3">
                    <p className="text-xs font-bold uppercase tracking-[0.14em] text-gold">Verified</p>
                    <p className="mt-1 font-display text-xl font-bold text-forest">
                      {job.counters?.results_verified ?? 0}
                    </p>
                  </div>
                  <div className="rounded-2xl bg-white/55 p-3">
                    <p className="text-xs font-bold uppercase tracking-[0.14em] text-gold">Matches</p>
                    <p className="mt-1 font-display text-xl font-bold text-forest">
                      {job.counters?.matches_created ?? job.counters?.results_found ?? 0}
                    </p>
                  </div>
                </div>

                {job.status === "running" || progress > 0 ? (
                  <div className="mt-4">
                    <div className="mb-2 flex justify-between text-sm">
                      <span className="font-semibold text-forest">Progress</span>
                      <span className="text-muted-foreground">{progress}%</span>
                    </div>
                    <Progress value={progress} className="h-2.5" />
                  </div>
                ) : null}

                {job.error_message ? (
                  <p className="mt-4 rounded-2xl bg-destructive/10 px-3 py-2 text-sm text-destructive">{job.error_message}</p>
                ) : null}

                <div className="mt-5 flex flex-wrap gap-2">
                  <Link to={href}>
                    <Button>
                      <Play className="h-4 w-4" />
                      {job.status === "planned" || job.status === "pending" ? "Review plan" : "Open job"}
                    </Button>
                  </Link>
                  {job.search_profile_id ? (
                    <Link to={`/searches/${job.search_profile_id}`}>
                      <Button variant="outline">Edit search</Button>
                    </Link>
                  ) : null}
                </div>
              </Panel>
            );
          })}
        </div>
      ) : null}
    </div>
  );
}
