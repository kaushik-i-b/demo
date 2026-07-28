import { FormEvent, useCallback, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { ArrowLeft, CalendarDays, Mail, NotebookPen, Plus, SquareCheckBig } from "lucide-react";
import { api } from "../lib/api";
import { formatDate, titleize } from "../lib/utils";
import type { ActivityType, PipelineActivity } from "../types";
import { Badge, Button, Input, Select, Spinner, Tabs, Textarea, useToast } from "../components/ui";
import { EmptyState, ErrorState, Field, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

const activityTypes: ActivityType[] = ["note", "email", "meeting", "task"];

function ActivityList({ activities }: { activities: PipelineActivity[] }) {
  if (!activities.length) {
    return <EmptyState title="No records yet" description="Add an activity to capture the relationship context for this investor." />;
  }

  return (
    <div className="space-y-3">
      {activities.map((activity) => (
        <div key={activity.id} className="rounded-2xl bg-white/60 p-4">
          <div className="flex flex-wrap items-center gap-2">
            <Badge variant="gold">{titleize(activity.activity_type)}</Badge>
            <p className="font-semibold text-forest">{activity.title}</p>
          </div>
          {activity.body ? <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-muted-foreground">{activity.body}</p> : null}
          <p className="mt-3 text-xs text-muted-foreground">
            Created {formatDate(activity.created_at)} {activity.due_at ? `• Due ${formatDate(activity.due_at)}` : ""}
          </p>
        </div>
      ))}
    </div>
  );
}

export function PipelineDetailPage() {
  const { id = "" } = useParams();
  const { toast } = useToast();
  const [tab, setTab] = useState("timeline");
  const [activityType, setActivityType] = useState<ActivityType>("note");
  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [dueAt, setDueAt] = useState("");
  const [saving, setSaving] = useState(false);
  const load = useCallback(() => api.pipeline.get(id), [id]);
  const { data: entry, loading, error, refresh, setData } = useResource(load);
  const activities = entry?.activities ?? [];
  const byType = useMemo(
    () => ({
      note: activities.filter((item) => item.activity_type === "note"),
      email: activities.filter((item) => item.activity_type === "email"),
      meeting: activities.filter((item) => item.activity_type === "meeting"),
      task: activities.filter((item) => item.activity_type === "task"),
    }),
    [activities],
  );

  async function addActivity(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    try {
      const created = await api.pipeline.addActivity(id, {
        activity_type: activityType,
        title,
        body,
        due_at: dueAt || null,
      });
      if (entry) setData({ ...entry, activities: [created, ...(entry.activities ?? [])] });
      setTitle("");
      setBody("");
      setDueAt("");
      toast({ variant: "success", title: "Activity added", description: `${title} is now on the relationship timeline.` });
    } catch (err) {
      toast({ variant: "error", title: "Activity failed", description: err instanceof Error ? err.message : "Unable to add activity." });
    } finally {
      setSaving(false);
    }
  }

  if (loading) return <LoadingState label="Loading pipeline detail" />;
  if (error) return <ErrorState message={error} onRetry={refresh} />;
  if (!entry) return <EmptyState title="Pipeline entry not found" description="This relationship may have been removed or has not been created yet." />;

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow={titleize(entry.status)}
        title={entry.investor?.name ?? `Investor ${entry.investor_id}`}
        description="Manage the notes, meetings, emails, tasks, status changes, and generated outreach for this fundraising relationship."
        action={<Link to="/pipeline"><Button variant="outline"><ArrowLeft className="h-4 w-4" /> Back to board</Button></Link>}
      />

      <div className="grid gap-6 xl:grid-cols-[0.85fr_1.15fr]">
        <Panel>
          <h3 className="font-display text-2xl font-bold text-forest">Add relationship activity</h3>
          <form className="mt-5 space-y-4" onSubmit={addActivity}>
            <Field label="Type">
              <Select value={activityType} onChange={(event) => setActivityType(event.target.value as ActivityType)} options={activityTypes.map((item) => ({ value: item, label: titleize(item) }))} />
            </Field>
            <Field label="Title">
              <Input value={title} onChange={(event) => setTitle(event.target.value)} placeholder="Intro call scheduled" required />
            </Field>
            <Field label="Body">
              <Textarea value={body} onChange={(event) => setBody(event.target.value)} placeholder="Capture context, next steps, objections, or meeting notes." />
            </Field>
            <Field label="Due date">
              <Input type="datetime-local" value={dueAt} onChange={(event) => setDueAt(event.target.value)} />
            </Field>
            <Button type="submit" disabled={saving}>
              {saving ? <Spinner label="Adding" /> : <><Plus className="h-4 w-4" /> Add activity</>}
            </Button>
          </form>

          <div className="mt-6 rounded-2xl bg-sage/55 p-4 text-sm">
            <p className="font-semibold text-forest">Relationship summary</p>
            <p className="mt-1 text-muted-foreground">Priority {entry.priority} • Next follow-up {formatDate(entry.next_follow_up_at)}</p>
          </div>
        </Panel>

        <Panel>
          <Tabs
            value={tab}
            onValueChange={setTab}
            items={[
              { value: "timeline", label: "Timeline", content: <ActivityList activities={activities} /> },
              { value: "notes", label: "Notes", content: <ActivityList activities={byType.note} /> },
              { value: "emails", label: "Emails", content: <ActivityList activities={byType.email} /> },
              { value: "meetings", label: "Meetings", content: <ActivityList activities={byType.meeting} /> },
              { value: "tasks", label: "Tasks", content: <ActivityList activities={byType.task} /> },
              {
                value: "status",
                label: "Status history",
                content: entry.status_history?.length ? (
                  <div className="space-y-3">
                    {entry.status_history.map((item) => (
                      <div key={item.id} className="rounded-2xl bg-white/60 p-4">
                        <p className="font-semibold text-forest">{titleize(item.from_status ?? "created")} → {titleize(item.to_status)}</p>
                        {item.note ? <p className="mt-1 text-sm text-muted-foreground">{item.note}</p> : null}
                        <p className="mt-2 text-xs text-muted-foreground">{formatDate(item.created_at)}</p>
                      </div>
                    ))}
                  </div>
                ) : (
                  <EmptyState title="No status history" description="Pipeline moves will create a status trail for auditability." />
                ),
              },
            ]}
          />
        </Panel>
      </div>

      <div className="mt-6 grid gap-4 md:grid-cols-4">
        <Panel className="flex items-center gap-3"><NotebookPen className="h-5 w-5 text-gold" /><span className="font-semibold text-forest">{byType.note.length} notes</span></Panel>
        <Panel className="flex items-center gap-3"><Mail className="h-5 w-5 text-gold" /><span className="font-semibold text-forest">{byType.email.length} emails</span></Panel>
        <Panel className="flex items-center gap-3"><CalendarDays className="h-5 w-5 text-gold" /><span className="font-semibold text-forest">{byType.meeting.length} meetings</span></Panel>
        <Panel className="flex items-center gap-3"><SquareCheckBig className="h-5 w-5 text-gold" /><span className="font-semibold text-forest">{byType.task.length} tasks</span></Panel>
      </div>
    </div>
  );
}
