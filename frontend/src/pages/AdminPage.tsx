import { FormEvent, useCallback, useState } from "react";
import { Activity, Ban, Database, Play, RefreshCw, ServerCog, type LucideIcon } from "lucide-react";
import { api } from "../lib/api";
import { formatDate, titleize } from "../lib/utils";
import type { AdminStats, DomainBlacklistEntry, Job, JobType } from "../types";
import { Badge, Button, Input, Select, Spinner, Textarea, useToast } from "../components/ui";
import { EmptyState, ErrorState, Field, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

const jobTypes: JobType[] = ["discover", "crawl", "recrawl", "embed", "match", "news_refresh", "thesis_update", "portfolio_detect"];

interface AdminData {
  stats: AdminStats;
  jobs: Job[];
  blacklist: DomainBlacklistEntry[];
}

const emptyStats: AdminStats = {
  investors: 0,
  crawled_pages: 0,
  pending_jobs: 0,
  failed_jobs: 0,
  blacklisted_domains: 0,
  health: { api: "degraded" },
};

type StatItem = [string, number, LucideIcon];

function healthVariant(status?: string) {
  if (status === "ok") return "sage";
  if (status === "down") return "danger";
  return "gold";
}

export function AdminPage() {
  const { toast } = useToast();
  const [jobType, setJobType] = useState<JobType>("crawl");
  const [jobPayload, setJobPayload] = useState("{\n  \"limit\": 25\n}");
  const [domain, setDomain] = useState("");
  const [reason, setReason] = useState("");
  const [creatingJob, setCreatingJob] = useState(false);
  const [addingDomain, setAddingDomain] = useState(false);
  const load = useCallback(async (): Promise<AdminData> => {
    const [stats, jobs, blacklist] = await Promise.all([api.admin.stats(), api.admin.jobs(), api.admin.blacklist()]);
    return { stats, jobs, blacklist };
  }, []);
  const { data, loading, error, refresh, setData } = useResource(load);
  const stats = data?.stats ?? emptyStats;
  const jobs = data?.jobs ?? [];
  const blacklist = data?.blacklist ?? [];

  async function createJob(event: FormEvent) {
    event.preventDefault();
    setCreatingJob(true);
    try {
      const payload = jobPayload.trim() ? JSON.parse(jobPayload) : {};
      const job = await api.admin.createJob({ job_type: jobType, payload });
      setData(data ? { ...data, jobs: [job, ...data.jobs] } : data);
      toast({ variant: "success", title: "Job queued", description: `${titleize(job.job_type)} is ${job.status}.` });
    } catch (err) {
      toast({ variant: "error", title: "Job failed", description: err instanceof Error ? err.message : "Unable to create job. Check JSON payload." });
    } finally {
      setCreatingJob(false);
    }
  }

  async function addBlacklist(event: FormEvent) {
    event.preventDefault();
    setAddingDomain(true);
    try {
      const entry = await api.admin.addBlacklist({ domain, reason });
      setData(data ? { ...data, blacklist: [entry, ...data.blacklist] } : data);
      setDomain("");
      setReason("");
      toast({ variant: "success", title: "Domain blacklisted", description: `${entry.domain} will be skipped by crawlers.` });
    } catch (err) {
      toast({ variant: "error", title: "Blacklist failed", description: err instanceof Error ? err.message : "Unable to blacklist domain." });
    } finally {
      setAddingDomain(false);
    }
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Admin"
        title="Operate crawlers, jobs, blacklist, stats, and health."
        description="Manage background intelligence workflows and monitor system readiness from one production operations surface."
        action={
          <Button variant="outline" onClick={refresh}>
            <RefreshCw className="h-4 w-4" /> Refresh
          </Button>
        }
      />

      {loading ? <LoadingState label="Loading admin console" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}

      {!loading && !error ? (
        <>
          <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-5">
            {([
              ["Investors", stats.investors, Database],
              ["Crawled pages", stats.crawled_pages, Activity],
              ["Pending jobs", stats.pending_jobs, ServerCog],
              ["Failed jobs", stats.failed_jobs, Ban],
              ["Blacklisted", stats.blacklisted_domains, Ban],
            ] satisfies StatItem[]).map(([label, value, Icon]) => (
              <Panel key={String(label)} interactive>
                <div className="flex items-center justify-between">
                  <div>
                    <p className="text-sm text-muted-foreground">{String(label)}</p>
                    <p className="mt-2 font-display text-3xl font-bold text-forest">{Number(value)}</p>
                  </div>
                  <Icon className="h-6 w-6 text-gold" />
                </div>
              </Panel>
            ))}
          </div>

          <div className="mt-6 grid gap-6 xl:grid-cols-[0.85fr_1.15fr]">
            <Panel>
              <h3 className="font-display text-2xl font-bold text-forest">Crawler and job management</h3>
              <form className="mt-5 space-y-4" onSubmit={createJob}>
                <Field label="Job type">
                  <Select value={jobType} onChange={(event) => setJobType(event.target.value as JobType)} options={jobTypes.map((item) => ({ value: item, label: titleize(item) }))} />
                </Field>
                <Field label="Payload JSON">
                  <Textarea className="font-mono text-xs" value={jobPayload} onChange={(event) => setJobPayload(event.target.value)} />
                </Field>
                <Button type="submit" disabled={creatingJob}>
                  {creatingJob ? <Spinner label="Queueing" /> : <><Play className="h-4 w-4" /> Queue job</>}
                </Button>
              </form>

              <div className="mt-6">
                <h4 className="font-semibold text-forest">System health</h4>
                <div className="mt-3 flex flex-wrap gap-2">
                  {Object.entries(stats.health).map(([service, status]) => (
                    <Badge key={service} variant={healthVariant(status)}>
                      {titleize(service)}: {status}
                    </Badge>
                  ))}
                </div>
              </div>
            </Panel>

            <Panel>
              <h3 className="font-display text-2xl font-bold text-forest">Recent jobs</h3>
              {jobs.length ? (
                <div className="mt-4 space-y-3">
                  {jobs.slice(0, 10).map((job) => (
                    <div key={job.id} className="rounded-2xl bg-white/60 p-4">
                      <div className="flex flex-wrap items-center gap-2">
                        <Badge variant="gold">{titleize(job.job_type)}</Badge>
                        <Badge variant={job.status === "failed" ? "danger" : job.status === "completed" ? "sage" : "outline"}>{titleize(job.status)}</Badge>
                        <span className="text-xs text-muted-foreground">Attempts {job.attempts}/{job.max_attempts}</span>
                      </div>
                      {job.error_message ? <p className="mt-2 text-sm text-destructive">{job.error_message}</p> : null}
                      <p className="mt-2 text-xs text-muted-foreground">Created {formatDate(job.created_at)} • Completed {formatDate(job.completed_at)}</p>
                    </div>
                  ))}
                </div>
              ) : (
                <EmptyState title="No jobs recorded" description="Queued crawler, embedding, matching, and refresh jobs will appear here." />
              )}
            </Panel>
          </div>

          <div className="mt-6 grid gap-6 xl:grid-cols-[0.85fr_1.15fr]">
            <Panel>
              <h3 className="font-display text-2xl font-bold text-forest">Blacklist domain</h3>
              <form className="mt-5 space-y-4" onSubmit={addBlacklist}>
                <Field label="Domain">
                  <Input value={domain} onChange={(event) => setDomain(event.target.value)} placeholder="example.com" required />
                </Field>
                <Field label="Reason">
                  <Textarea value={reason} onChange={(event) => setReason(event.target.value)} placeholder="Non-investor source, spam, blocked, or irrelevant." required />
                </Field>
                <Button type="submit" variant="destructive" disabled={addingDomain}>
                  {addingDomain ? <Spinner label="Adding" /> : <><Ban className="h-4 w-4" /> Add blacklist entry</>}
                </Button>
              </form>
            </Panel>

            <Panel>
              <h3 className="font-display text-2xl font-bold text-forest">Blacklisted domains</h3>
              {blacklist.length ? (
                <div className="mt-4 space-y-3">
                  {blacklist.map((entry) => (
                    <div key={entry.id} className="rounded-2xl bg-white/60 p-4">
                      <p className="font-semibold text-forest">{entry.domain}</p>
                      <p className="mt-1 text-sm text-muted-foreground">{entry.reason}</p>
                      <p className="mt-2 text-xs text-muted-foreground">Added {formatDate(entry.created_at)}</p>
                    </div>
                  ))}
                </div>
              ) : (
                <EmptyState title="No blacklisted domains" description="Domains excluded from discovery and crawling will appear here." />
              )}
            </Panel>
          </div>
        </>
      ) : null}
    </div>
  );
}
