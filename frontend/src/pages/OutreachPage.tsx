import { FormEvent, useCallback, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { Copy, MailPlus, Save, WandSparkles } from "lucide-react";
import { api } from "../lib/api";
import { titleize } from "../lib/utils";
import type { OutreachMessage, OutreachType } from "../types";
import { Badge, Button, Input, Select, Spinner, Tabs, Textarea, useToast } from "../components/ui";
import { EmptyState, ErrorState, Field, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

const outreachTypes: OutreachType[] = ["cold_email", "warm_intro", "linkedin", "follow_up", "thank_you"];

export function OutreachPage() {
  const { toast } = useToast();
  const [selectedPipelineId, setSelectedPipelineId] = useState("");
  const [type, setType] = useState<OutreachType>("cold_email");
  const [tone, setTone] = useState("Warm, concise, founder-led");
  const [context, setContext] = useState("");
  const [subject, setSubject] = useState("");
  const [body, setBody] = useState("");
  const [messageId, setMessageId] = useState("");
  const [generating, setGenerating] = useState(false);
  const [saving, setSaving] = useState(false);
  const [tab, setTab] = useState("compose");
  const loadPipeline = useCallback(() => api.pipeline.list(), []);
  const { data: pipeline, loading, error, refresh } = useResource(loadPipeline);
  const loadCompletedSourcing = useCallback(() => api.sourcing.listJobs({ status: "completed" }), []);
  const { data: completedSourcingJobs, loading: sourcingLoading } = useResource(loadCompletedSourcing);
  const loadMessages = useCallback(() => api.outreach.list({ pipeline_entry_id: selectedPipelineId || undefined }), [selectedPipelineId]);
  const { data: messages, refresh: refreshMessages } = useResource(loadMessages);
  const entries = pipeline ?? [];
  const existing = useMemo(() => messages ?? [], [messages]);
  const hasCompletedSourcing = (completedSourcingJobs ?? []).some((job) => job.status === "completed");

  async function generate(event: FormEvent) {
    event.preventDefault();
    if (!selectedPipelineId) {
      toast({ variant: "error", title: "Choose an investor", description: "Select a pipeline relationship before generating outreach." });
      return;
    }
    setGenerating(true);
    try {
      const message = await api.outreach.generate({ pipeline_entry_id: selectedPipelineId, outreach_type: type, context, tone });
      setMessageId(message.id);
      setSubject(message.subject ?? "");
      setBody(message.edited_body ?? message.body);
      setTab("compose");
      await refreshMessages();
      toast({ variant: "success", title: "Outreach generated", description: `${titleize(type)} draft is ready to edit.` });
    } catch (err) {
      toast({ variant: "error", title: "Generation failed", description: err instanceof Error ? err.message : "Unable to generate outreach." });
    } finally {
      setGenerating(false);
    }
  }

  async function saveDraft() {
    if (!messageId) {
      toast({ variant: "info", title: "Generate first", description: "Create a draft before saving edits." });
      return;
    }
    setSaving(true);
    try {
      await api.outreach.save(messageId, { subject, edited_body: body });
      await refreshMessages();
      toast({ variant: "success", title: "Draft saved", description: "Edited outreach is stored with the pipeline relationship." });
    } catch (err) {
      toast({ variant: "error", title: "Save failed", description: err instanceof Error ? err.message : "Unable to save outreach." });
    } finally {
      setSaving(false);
    }
  }

  async function copyDraft() {
    await navigator.clipboard.writeText(subject ? `${subject}\n\n${body}` : body);
    toast({ variant: "success", title: "Copied", description: "Draft copied to clipboard." });
  }

  function loadExisting(message: OutreachMessage) {
    setMessageId(message.id);
    setType(message.outreach_type);
    setSubject(message.subject ?? "");
    setBody(message.edited_body ?? message.body);
    setTab("compose");
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="AI outreach"
        title="Generate personalized investor communications."
        description="Draft cold emails, warm intros, LinkedIn notes, follow-ups, and thank-you messages from investor and startup context."
      />

      {loading || sourcingLoading ? <LoadingState label="Loading pipeline relationships" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}
      {!loading && !sourcingLoading && !error && !hasCompletedSourcing && !entries.length ? (
        <EmptyState
          title="Outreach unlocks after sourcing completes"
          description="Run and complete a sourcing job to discover real investors before drafting outreach. No mock investor pipeline is shown here."
          action={<Link to="/searches"><Button>Create or review a search</Button></Link>}
        />
      ) : null}
      {!loading && !sourcingLoading && !error && !hasCompletedSourcing && entries.length ? (
        <Panel className="mb-6 border-gold/30 bg-gold/12">
          <p className="font-semibold text-forest">Sourcing has not completed yet.</p>
          <p className="mt-1 text-sm text-muted-foreground">
            You can continue using existing pipeline outreach, and newly sourced outreach will unlock after a completed sourcing job.
          </p>
        </Panel>
      ) : null}
      {!loading && !sourcingLoading && !error && hasCompletedSourcing && !entries.length ? (
        <EmptyState title="No pipeline entries" description="Add a sourced or matched investor to your pipeline before generating personalized outreach." />
      ) : null}

      {!loading && !sourcingLoading && !error && entries.length ? (
        <div className="grid gap-6 xl:grid-cols-[0.85fr_1.15fr]">
          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">Generation brief</h3>
            <form className="mt-5 space-y-4" onSubmit={generate}>
              <Field label="Pipeline relationship">
                <Select
                  value={selectedPipelineId}
                  onChange={(event) => setSelectedPipelineId(event.target.value)}
                  placeholder="Choose investor"
                  options={entries.map((entry) => ({ value: entry.id, label: entry.investor?.name ?? entry.investor_id }))}
                />
              </Field>
              <Field label="Outreach type">
                <Select value={type} onChange={(event) => setType(event.target.value as OutreachType)} options={outreachTypes.map((item) => ({ value: item, label: titleize(item) }))} />
              </Field>
              <Field label="Tone">
                <Input value={tone} onChange={(event) => setTone(event.target.value)} />
              </Field>
              <Field label="Extra context">
                <Textarea value={context} onChange={(event) => setContext(event.target.value)} placeholder="Mention recent portfolio fit, shared connection, or a fundraising milestone." />
              </Field>
              <Button type="submit" disabled={generating} className="w-full">
                {generating ? <Spinner label="Generating" /> : <><WandSparkles className="h-4 w-4" /> Generate draft</>}
              </Button>
            </form>
          </Panel>

          <Panel>
            <Tabs
              value={tab}
              onValueChange={setTab}
              items={[
                {
                  value: "compose",
                  label: "Compose",
                  content: (
                    <div className="space-y-4">
                      <Field label="Subject">
                        <Input value={subject} onChange={(event) => setSubject(event.target.value)} placeholder="Subject line for email-style channels" />
                      </Field>
                      <Field label="Draft body">
                        <Textarea className="min-h-80" value={body} onChange={(event) => setBody(event.target.value)} placeholder="Generate a draft or paste your own copy." />
                      </Field>
                      <div className="flex flex-wrap gap-2">
                        <Button onClick={saveDraft} disabled={saving}>{saving ? <Spinner label="Saving" /> : <><Save className="h-4 w-4" /> Save edits</>}</Button>
                        <Button variant="outline" onClick={copyDraft}><Copy className="h-4 w-4" /> Copy</Button>
                      </div>
                    </div>
                  ),
                },
                {
                  value: "history",
                  label: "History",
                  content: existing.length ? (
                    <div className="space-y-3">
                      {existing.map((message) => (
                        <button
                          key={message.id}
                          className="w-full rounded-2xl bg-white/60 p-4 text-left transition hover:bg-white"
                          onClick={() => loadExisting(message)}
                          type="button"
                        >
                          <div className="flex flex-wrap items-center gap-2">
                            <Badge variant="gold">{titleize(message.outreach_type)}</Badge>
                            {message.is_sent ? <Badge variant="sage">Sent</Badge> : <Badge variant="outline">Draft</Badge>}
                          </div>
                          <p className="mt-2 font-semibold text-forest">{message.subject ?? "No subject"}</p>
                          <p className="mt-1 line-clamp-2 text-sm text-muted-foreground">{message.edited_body ?? message.body}</p>
                        </button>
                      ))}
                    </div>
                  ) : (
                    <EmptyState title="No outreach history" description="Generated and saved messages for the selected pipeline entry will appear here." />
                  ),
                },
              ]}
            />
          </Panel>
        </div>
      ) : null}

      <Panel className="mt-6">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h3 className="font-display text-2xl font-bold text-forest">Channel coverage</h3>
            <p className="text-sm text-muted-foreground">The generator supports every requested outreach motion.</p>
          </div>
          <div className="flex flex-wrap gap-2">
            {outreachTypes.map((item) => <Badge key={item} variant="sage"><MailPlus className="mr-1 h-3 w-3" /> {titleize(item)}</Badge>)}
          </div>
        </div>
      </Panel>
    </div>
  );
}
