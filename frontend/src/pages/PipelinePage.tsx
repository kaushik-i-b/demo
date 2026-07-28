import { useCallback, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { DndContext, DragEndEvent, PointerSensor, useDraggable, useDroppable, useSensor, useSensors } from "@dnd-kit/core";
import { CSS } from "@dnd-kit/utilities";
import { CalendarClock, GripVertical } from "lucide-react";
import { api } from "../lib/api";
import { formatDate, titleize } from "../lib/utils";
import type { PipelineEntry, PipelineStatus } from "../types";
import { Badge, Button, useToast } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

const columns: Array<{ status: PipelineStatus; label: string }> = [
  { status: "prospect", label: "Prospect" },
  { status: "research", label: "Research" },
  { status: "contacted", label: "Contacted" },
  { status: "meeting_scheduled", label: "Meeting" },
  { status: "due_diligence", label: "DD" },
  { status: "rejected", label: "Rejected" },
  { status: "invested", label: "Invested" },
];

function PipelineCard({ entry }: { entry: PipelineEntry }) {
  const { attributes, listeners, setNodeRef, transform, isDragging } = useDraggable({ id: entry.id, data: { entry } });
  const style = transform ? { transform: CSS.Translate.toString(transform) } : undefined;

  return (
    <div
      ref={setNodeRef}
      style={style}
      className={isDragging ? "relative z-50 opacity-80" : ""}
      {...attributes}
    >
      <div className="rounded-2xl border border-border bg-white/80 p-4 shadow-sm transition hover:border-gold/60">
        <div className="mb-3 flex items-start justify-between gap-3">
          <div>
            <Link to={`/pipeline/${entry.id}`} className="font-semibold text-forest hover:underline">
              {entry.investor?.name ?? `Investor ${entry.investor_id.slice(0, 8)}`}
            </Link>
            <p className="mt-1 text-xs text-muted-foreground">Priority {entry.priority}</p>
          </div>
          <button className="cursor-grab rounded-xl p-1 text-muted-foreground hover:bg-sage" {...listeners} aria-label="Drag pipeline card">
            <GripVertical className="h-4 w-4" />
          </button>
        </div>
        {entry.investor?.sectors?.length ? (
          <div className="mb-3 flex flex-wrap gap-1.5">
            {entry.investor.sectors.slice(0, 3).map((sector) => <Badge key={sector} variant="outline">{sector}</Badge>)}
          </div>
        ) : null}
        <div className="flex items-center gap-2 text-xs text-muted-foreground">
          <CalendarClock className="h-4 w-4" />
          Follow-up: {formatDate(entry.next_follow_up_at)}
        </div>
      </div>
    </div>
  );
}

function PipelineColumn({ status, label, entries }: { status: PipelineStatus; label: string; entries: PipelineEntry[] }) {
  const { setNodeRef, isOver } = useDroppable({ id: status });

  return (
    <div ref={setNodeRef} className="min-h-[28rem] w-80 shrink-0">
      <div className="mb-3 flex items-center justify-between px-1">
        <h3 className="font-display text-xl font-bold text-forest">{label}</h3>
        <Badge variant="sage">{entries.length}</Badge>
      </div>
      <div className={`min-h-[24rem] space-y-3 rounded-3xl border p-3 transition ${isOver ? "border-gold bg-gold/12" : "border-white/60 bg-white/45"}`}>
        {entries.map((entry) => <PipelineCard key={entry.id} entry={entry} />)}
        {!entries.length ? (
          <div className="grid h-32 place-items-center rounded-2xl border border-dashed border-primary/15 text-center text-xs font-semibold text-muted-foreground">
            Drop investors into {label}
          </div>
        ) : null}
      </div>
    </div>
  );
}

export function PipelinePage() {
  const { toast } = useToast();
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 8 } }));
  const load = useCallback(() => api.pipeline.list(), []);
  const { data, loading, error, refresh, setData } = useResource(load);
  const entries = data ?? [];
  const grouped = useMemo(
    () =>
      columns.reduce<Record<PipelineStatus, PipelineEntry[]>>((acc, column) => {
        acc[column.status] = entries
          .filter((entry) => entry.status === column.status)
          .sort((a, b) => a.position - b.position);
        return acc;
      }, {} as Record<PipelineStatus, PipelineEntry[]>),
    [entries],
  );

  async function onDragEnd(event: DragEndEvent) {
    const activeEntry = event.active.data.current?.entry as PipelineEntry | undefined;
    const nextStatus = event.over?.id as PipelineStatus | undefined;
    if (!activeEntry || !nextStatus || activeEntry.status === nextStatus) return;

    const nextPosition = grouped[nextStatus].length;
    setData(entries.map((entry) => (entry.id === activeEntry.id ? { ...entry, status: nextStatus, position: nextPosition } : entry)));
    try {
      await api.pipeline.move(activeEntry.id, { status: nextStatus, position: nextPosition });
      toast({ variant: "success", title: "Pipeline updated", description: `${activeEntry.investor?.name ?? "Investor"} moved to ${titleize(nextStatus)}.` });
    } catch (err) {
      setData(entries);
      toast({ variant: "error", title: "Move failed", description: err instanceof Error ? err.message : "Unable to move pipeline card." });
    }
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Fundraising CRM"
        title="Move investor relationships from Prospect to Invested."
        description="Drag cards between stages, inspect details, and keep next follow-ups visible while fundraising momentum builds."
      />

      {loading ? <LoadingState label="Loading pipeline" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}
      {!loading && !error && !entries.length ? (
        <EmptyState
          title="Your pipeline is empty"
          description="Add investors from the Matches page or create pipeline entries from API data to start managing relationships."
          action={<Link to="/matches"><Button>Review matches</Button></Link>}
        />
      ) : null}

      {!loading && !error && entries.length ? (
        <Panel className="overflow-hidden">
          <DndContext sensors={sensors} onDragEnd={onDragEnd}>
            <div className="flex gap-4 overflow-x-auto pb-3">
              {columns.map((column) => (
                <PipelineColumn key={column.status} status={column.status} label={column.label} entries={grouped[column.status]} />
              ))}
            </div>
          </DndContext>
        </Panel>
      ) : null}
    </div>
  );
}
