import { useCallback } from "react";
import { Activity, ArrowUpRight, Sparkles, Target, UsersRound, Workflow } from "lucide-react";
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
import type { DashboardStats, PipelineStatus } from "../types";
import { Badge, Progress } from "../components/ui";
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

export function DashboardPage() {
  const load = useCallback(() => api.dashboard.get(), []);
  const { data, loading, error, refresh } = useResource(load);
  const stats = data ?? emptyStats;
  const pipelineTotal = pipelineOrder.reduce((sum, status) => sum + (stats.pipeline_counts[status] ?? 0), 0);
  const pipelineRows = pipelineOrder.map((status) => ({ status, count: stats.pipeline_counts[status] ?? 0 }));

  if (loading) return <LoadingState label="Loading dashboard intelligence" />;
  if (error) return <ErrorState message={error} onRetry={refresh} />;

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Command center"
        title="Fundraising signal, pipeline movement, and next actions."
        description="Track investor coverage, match quality, relationship activity, and recommendations from one operating view."
      />

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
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
    </div>
  );
}
