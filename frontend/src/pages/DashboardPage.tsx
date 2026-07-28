import { useCallback } from "react";
import { Link } from "react-router-dom";
import { Activity, ArrowUpRight, CheckCircle2, Clock, Mail, Play, Search, Sparkles, Target, UsersRound, Workflow } from "lucide-react";
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { api } from "../lib/api";
import { compactNumber, titleize } from "../lib/utils";
import type { DashboardStats, PipelineStatus, SourcingJob, SourcingResult, WorkspaceStatus } from "../types";
import { Badge, Button, Progress } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

const pipelineOrder: PipelineStatus[] = [
  "prospect",
  "research",
  "contacted",
  "meeting_scheduled",
  "due_diligence",
  "rejected",
  "invested",
];

const chartColors = ["#0B3D2E", "#C4A35A", "#6F8E65", "#9CAF88", "#D5C084", "#426C59"];

const emptyStats: DashboardStats = {
  pipeline_counts: {
    prospect: 0,
    research: 0,
    contacted: 0,
    meeting_scheduled: 0,
    due_diligence: 0,
    rejected: 0,
    invested: 0,
  },
  investor_type_distribution: [],
  stage_distribution: [],
  match_score_distribution: [],
  monthly_activity: [],
  recent_activity: [],
  totals: { investors: 0, matches: 0, pipeline: 0, recommendations: 0 },
};

function StatCard({ label, value, icon: Icon }: { label: string; value: number; icon: typeof UsersRound }) {
  return (
    <Panel interactive className="p-5">
      <div className="flex items-center justify-between">
        <div>
          <p className="text-sm font-semibold text-muted-foreground">{label}</p>
          <p className="mt-2 font-display text-4xl font-bold text-forest">{compactNumber(value)}</p>
        </div>
        <div className="grid h-12 w-12 place-items-center rounded-2xl bg-gold/18 text-forest">
          <Icon className="h-6 w-6" />
        </div>
      </div>
    </Panel>
  );
}

interface DashboardData {
  workspace: WorkspaceStatus;
  stats: DashboardStats;
  runningJobs: SourcingJob[];
  strongestMatches: SourcingResult[];
  recentDiscoveries: SourcingResult[];
}

function hasActivity(stats: DashboardStats): boolean {
  return Object.values(stats.totals).some((value) => value > 0);
}

function statusJobId(status: WorkspaceStatus): string | null {
  return String(status.active_job_id ?? status.plan_job_id ?? status.latest_job_id ?? status.current_job?.id ?? "") || null;
}

function GuidedCard({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow: string;
  title: string;
  description: string;
  action: React.ReactNode;
}) {
  return (
    <Panel className="atmosphere overflow-hidden p-8">
      <div className="relative z-10 max-w-3xl">
        <Badge variant="gold">{eyebrow}</Badge>
        <h3 className="mt-4 font-display text-4xl font-bold text-forest">{title}</h3>
        <p className="mt-3 text-base leading-7 text-muted-foreground">{description}</p>
        <div className="mt-6">{action}</div>
      </div>
    </Panel>
  );
}

function GuidedNextAction({ workspace }: { workspace: WorkspaceStatus }) {
  const jobId = statusJobId(workspace);
  if (workspace.status === "no_startup") {
    return (
      <GuidedCard
        eyebrow="Step 1"
        title="Let's prepare your fundraising workspace"
        description="Create your startup profile so FundRaise AI can understand your stage, sector, geography, raise amount, traction, and positioning."
        action={<Link to="/startup"><Button variant="gold">Start</Button></Link>}
      />
    );
  }
  if (workspace.status === "needs_search") {
    return (
      <GuidedCard
        eyebrow="Step 2"
        title="Let's define your ideal investors"
        description="Build a saved search profile before any sourcing begins. You can review the plan before the first crawl starts."
        action={<Link to="/searches/new"><Button variant="gold"><Search className="h-4 w-4" /> Create Search</Button></Link>}
      />
    );
  }
  if (workspace.status === "needs_plan_review" && jobId) {
    return (
      <GuidedCard
        eyebrow="Step 3"
        title="Review your sourcing plan. Nothing has been crawled yet."
        description="Check the queries, sources, estimates, exclusions, and crawl rules before choosing Start Sourcing."
        action={<Link to={`/sourcing/${jobId}`}><Button variant="gold">Review</Button></Link>}
      />
    );
  }
  return (
    <GuidedCard
      eyebrow="Next action"
      title="Start with a saved investor search"
      description={workspace.message || workspace.next_action || "Create or preview a search profile to begin guided sourcing without showing empty analytics."}
      action={<Link to="/searches"><Button variant="gold">Open Searches</Button></Link>}
    />
  );
}

function SourcingRunningCard({ workspace }: { workspace: WorkspaceStatus }) {
  const job = workspace.current_job;
  const jobId = statusJobId(workspace);
  const progress = typeof job?.progress === "number" ? (job.progress <= 1 ? job.progress * 100 : job.progress) : 0;
  return (
    <Panel className="mb-6">
      <div className="flex flex-col gap-5 lg:flex-row lg:items-center lg:justify-between">
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <Badge variant="gold">Sourcing running</Badge>
            {job?.phase ? <Badge variant="sage">{titleize(String(job.phase))}</Badge> : null}
          </div>
          <h3 className="mt-3 font-display text-3xl font-bold text-forest">Live investor sourcing is in progress.</h3>
          <p className="mt-2 text-sm text-muted-foreground">
            {job?.current_url ?? job?.current_domain ?? "The sourcing worker is preparing the next website."}
          </p>
          <div className="mt-4 max-w-2xl">
            <Progress value={progress} className="h-3" />
          </div>
        </div>
        {jobId ? <Link to={`/sourcing/${jobId}`}><Button variant="gold">Open live job</Button></Link> : null}
      </div>
    </Panel>
  );
}

function V2ProgressSection({ data }: { data: DashboardData }) {
  const { workspace, runningJobs, strongestMatches, recentDiscoveries } = data;
  const investorsReady = Number(workspace.investors_ready ?? workspace.totals?.investors_ready ?? 0);
  const repliesWaiting = Number(workspace.replies_waiting ?? workspace.totals?.replies_waiting ?? 0);
  const followUpsDue = Number(workspace.follow_ups_due ?? workspace.totals?.follow_ups_due ?? 0);
  const discoveryCount = Number(workspace.recent_discoveries_count ?? recentDiscoveries.length);
  const todayProgress = investorsReady + repliesWaiting + followUpsDue + discoveryCount;
  const cards: React.ReactNode[] = [];

  if (todayProgress > 0) {
    cards.push(<StatCard key="today" label="Today's Progress" value={todayProgress} icon={CheckCircle2} />);
  }
  if (runningJobs.length > 0) {
    cards.push(<StatCard key="running" label="Running Jobs" value={runningJobs.length} icon={Play} />);
  }
  if (strongestMatches.length > 0) {
    cards.push(<StatCard key="strongest" label="Strongest Matches" value={strongestMatches.length} icon={Target} />);
  }
  if (investorsReady > 0) {
    cards.push(<StatCard key="ready" label="Investors Ready" value={investorsReady} icon={UsersRound} />);
  }
  if (repliesWaiting > 0) {
    cards.push(<StatCard key="replies" label="Replies Waiting" value={repliesWaiting} icon={Mail} />);
  }
  if (followUpsDue > 0) {
    cards.push(<StatCard key="followups" label="Follow Ups Due" value={followUpsDue} icon={Clock} />);
  }
  if (discoveryCount > 0) {
    cards.push(<StatCard key="discoveries" label="Recent Discoveries" value={discoveryCount} icon={Sparkles} />);
  }

  if (!cards.length) {
    return <GuidedNextAction workspace={workspace} />;
  }

  return (
    <>
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">{cards}</div>
      <div className="mt-6 grid gap-6 xl:grid-cols-2">
        {runningJobs.length ? (
          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">Running Jobs</h3>
            <div className="mt-4 space-y-3">
              {runningJobs.map((job) => (
                <Link key={job.id} to={`/sourcing/${job.id}`} className="block rounded-2xl bg-white/55 p-4 transition hover:bg-white">
                  <div className="flex flex-wrap items-center gap-2">
                    <Badge variant="gold">{titleize(job.status)}</Badge>
                    {job.phase ? <Badge variant="sage">{titleize(String(job.phase))}</Badge> : null}
                  </div>
                  <p className="mt-2 font-semibold text-forest">{job.search_profile?.name ?? job.current_domain ?? `Job ${job.id}`}</p>
                  <Progress value={typeof job.progress === "number" ? (job.progress <= 1 ? job.progress * 100 : job.progress) : 0} className="mt-3" />
                </Link>
              ))}
            </div>
          </Panel>
        ) : null}

        {strongestMatches.length ? (
          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">Strongest Matches</h3>
            <div className="mt-4 space-y-3">
              {strongestMatches.slice(0, 4).map((result) => (
                <div key={result.id} className="rounded-2xl bg-white/55 p-4">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <p className="font-semibold text-forest">{result.name}</p>
                      <p className="mt-1 line-clamp-2 text-sm text-muted-foreground">{result.reason}</p>
                    </div>
                    <Badge variant="gold">{Math.round(result.score ?? 0)}%</Badge>
                  </div>
                </div>
              ))}
            </div>
          </Panel>
        ) : null}

        {recentDiscoveries.length ? (
          <Panel className="xl:col-span-2">
            <h3 className="font-display text-2xl font-bold text-forest">Recent Discoveries</h3>
            <div className="mt-4 grid gap-3 lg:grid-cols-2">
              {recentDiscoveries.slice(0, 6).map((result) => (
                <div key={result.id} className="rounded-2xl bg-white/55 p-4">
                  <p className="font-semibold text-forest">{result.name}</p>
                  <p className="mt-1 text-sm text-muted-foreground">{result.domain ?? result.website ?? "No domain returned"}</p>
                </div>
              ))}
            </div>
          </Panel>
        ) : null}
      </div>
    </>
  );
}

export function DashboardPage() {
  const load = useCallback(async (): Promise<DashboardData> => {
    const workspace = await api.workspace.status();
    const stats = await api.dashboard.get().catch(() => emptyStats);
    const runningJobsFromStatus = Array.isArray(workspace.running_jobs) ? workspace.running_jobs : [];
    const runningJobs = runningJobsFromStatus.length
      ? runningJobsFromStatus
      : await api.sourcing.listJobs({ status: "running" }).catch(() => []);
    const jobId = statusJobId(workspace);
    const jobResults = jobId ? await api.sourcing.results(jobId).catch(() => []) : [];
    const strongestMatches = (workspace.strongest_matches?.length ? workspace.strongest_matches : jobResults)
      .filter((result) => result.status !== "excluded")
      .sort((a, b) => (b.score ?? 0) - (a.score ?? 0))
      .slice(0, 5);
    const recentDiscoveries = workspace.recent_discoveries?.length ? workspace.recent_discoveries : jobResults.slice(0, 6);
    return { workspace, stats, runningJobs, strongestMatches, recentDiscoveries };
  }, []);
  const { data, loading, error, refresh } = useResource(load);
  const stats = data?.stats ?? emptyStats;
  const pipelineTotal = pipelineOrder.reduce((sum, status) => sum + (stats.pipeline_counts[status] ?? 0), 0);
  const pipelineRows = pipelineOrder.map((status) => ({ status, count: stats.pipeline_counts[status] ?? 0 }));
  const realActivity = hasActivity(stats);

  if (loading) return <LoadingState label="Loading dashboard intelligence" />;
  if (error) return <ErrorState message={error} onRetry={refresh} />;

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Command center"
        title="Fundraising signal, pipeline movement, and next actions."
        description="Track investor coverage, match quality, relationship activity, and recommendations from one operating view."
      />

      {data?.workspace.status === "sourcing_running" ? <SourcingRunningCard workspace={data.workspace} /> : null}

      {data ? <V2ProgressSection data={data} /> : null}

      {realActivity ? (
        <>
          <div className="mt-6 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <StatCard label="Investors mapped" value={stats.totals.investors} icon={UsersRound} />
            <StatCard label="Scored matches" value={stats.totals.matches} icon={Target} />
            <StatCard label="Pipeline entries" value={stats.totals.pipeline} icon={Workflow} />
            <StatCard label="Recommendations" value={stats.totals.recommendations} icon={Sparkles} />
          </div>

      <div className="mt-6 grid gap-6 xl:grid-cols-[1.35fr_0.9fr]">
        <Panel>
          <div className="mb-4 flex items-center justify-between">
            <div>
              <h3 className="font-display text-2xl font-bold text-forest">Monthly activity</h3>
              <p className="text-sm text-muted-foreground">Outreach, meetings, and match refreshes.</p>
            </div>
            <Badge variant="gold">Live from API</Badge>
          </div>
          {stats.monthly_activity.length ? (
            <div className="h-80">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={stats.monthly_activity}>
                  <defs>
                    <linearGradient id="activityGradient" x1="0" x2="0" y1="0" y2="1">
                      <stop offset="0%" stopColor="#0B3D2E" stopOpacity={0.35} />
                      <stop offset="100%" stopColor="#0B3D2E" stopOpacity={0.02} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 3" stroke="rgba(11,61,46,0.12)" />
                  <XAxis dataKey="month" tickLine={false} axisLine={false} />
                  <YAxis tickLine={false} axisLine={false} />
                  <Tooltip />
                  <Area type="monotone" dataKey="outreach" stroke="#0B3D2E" fill="url(#activityGradient)" strokeWidth={3} />
                  <Area type="monotone" dataKey="meetings" stroke="#C4A35A" fill="rgba(196,163,90,0.12)" strokeWidth={3} />
                  <Area type="monotone" dataKey="matches" stroke="#6F8E65" fill="rgba(111,142,101,0.1)" strokeWidth={3} />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <EmptyState title="No activity yet" description="Generate matches, send outreach, or move investors through the pipeline to populate this trend." />
          )}
        </Panel>

        <Panel>
          <h3 className="font-display text-2xl font-bold text-forest">Pipeline distribution</h3>
          <div className="mt-5 space-y-4">
            {pipelineRows.map((row) => (
              <div key={row.status}>
                <div className="mb-2 flex items-center justify-between text-sm">
                  <span className="font-semibold text-forest">{titleize(row.status)}</span>
                  <span className="text-muted-foreground">{row.count}</span>
                </div>
                <Progress value={pipelineTotal ? (row.count / pipelineTotal) * 100 : 0} />
              </div>
            ))}
          </div>
        </Panel>
      </div>

      <div className="mt-6 grid gap-6 xl:grid-cols-2">
        <Panel>
          <h3 className="font-display text-2xl font-bold text-forest">Investor mix</h3>
          {stats.investor_type_distribution.length ? (
            <div className="mt-4 h-72">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={stats.investor_type_distribution} dataKey="value" nameKey="name" innerRadius={62} outerRadius={100} paddingAngle={4}>
                    {stats.investor_type_distribution.map((entry, index) => (
                      <Cell key={entry.name} fill={chartColors[index % chartColors.length]} />
                    ))}
                  </Pie>
                  <Tooltip />
                </PieChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <EmptyState title="No investor distribution" description="Investor records will appear here after discovery or crawling jobs create profiles." />
          )}
        </Panel>

        <Panel>
          <h3 className="font-display text-2xl font-bold text-forest">Match score bands</h3>
          {stats.match_score_distribution.length ? (
            <div className="mt-4 h-72">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={stats.match_score_distribution}>
                  <CartesianGrid strokeDasharray="3 3" stroke="rgba(11,61,46,0.12)" />
                  <XAxis dataKey="bucket" tickLine={false} axisLine={false} />
                  <YAxis tickLine={false} axisLine={false} />
                  <Tooltip />
                  <Bar dataKey="count" fill="#0B3D2E" radius={[12, 12, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <EmptyState title="No match scores yet" description="Run matching to see the spread of investor fit by confidence band." />
          )}
        </Panel>
      </div>

      <Panel className="mt-6">
        <h3 className="font-display text-2xl font-bold text-forest">Recent activity timeline</h3>
        {stats.recent_activity.length ? (
          <div className="mt-5 space-y-4">
            {stats.recent_activity.map((item) => (
              <div key={item.id} className="flex gap-4 rounded-2xl bg-white/55 p-4">
                <div className="grid h-10 w-10 place-items-center rounded-2xl bg-sage text-forest">
                  <Activity className="h-5 w-5" />
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <p className="font-semibold text-forest">{item.title}</p>
                    <Badge variant="outline">{titleize(item.type)}</Badge>
                  </div>
                  {item.body ? <p className="mt-1 text-sm text-muted-foreground">{item.body}</p> : null}
                </div>
                <ArrowUpRight className="h-4 w-4 text-muted-foreground" />
              </div>
            ))}
          </div>
        ) : (
          <EmptyState title="No activity recorded" description="Notes, meetings, outreach, and system jobs will form a chronological fundraising trail here." />
        )}
      </Panel>
        </>
      ) : null}
    </div>
  );
}
