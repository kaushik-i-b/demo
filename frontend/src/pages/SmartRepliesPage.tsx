import { FormEvent, useCallback, useMemo, useState } from "react";
import { Check, MessageSquareReply, Send } from "lucide-react";
import { api } from "../lib/api";
import { scorePercent, titleize } from "../lib/utils";
import type { SmartReply, SmartReplyClassification } from "../types";
import { Badge, Button, Input, Progress, Select, Spinner, Textarea, useToast } from "../components/ui";
import { EmptyState, ErrorState, Field, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

const classifications: SmartReplyClassification[] = ["interested", "not_now", "not_fit", "intro", "question", "meeting", "other"];

export function SmartRepliesPage() {
  const { toast } = useToast();
  const load = useCallback(() => api.smartReplies.list(), []);
  const { data, loading, error, refresh, setData } = useResource(load);
  const replies = data ?? [];
  const [fromEmail, setFromEmail] = useState("");
  const [subject, setSubject] = useState("");
  const [inboundBody, setInboundBody] = useState("");
  const [classification, setClassification] = useState<SmartReplyClassification>("question");
  const [draftBody, setDraftBody] = useState("");
  const [creating, setCreating] = useState(false);
  const [sending, setSending] = useState<string | null>(null);
  const [edits, setEdits] = useState<Record<string, string>>({});

  const waiting = useMemo(() => replies.filter((reply) => reply.status !== "sent" && reply.status !== "dismissed"), [replies]);

  async function createReply(event: FormEvent) {
    event.preventDefault();
    setCreating(true);
    try {
      const reply = await api.smartReplies.create({
        from_email: fromEmail || undefined,
        subject: subject || undefined,
        inbound_body: inboundBody,
        classification,
        suggested_body: draftBody || inboundBody,
      });
      setData([reply, ...replies]);
      setEdits((current) => ({ ...current, [reply.id]: reply.edited_body ?? reply.suggested_body }));
      setInboundBody("");
      setDraftBody("");
      toast({ variant: "success", title: "Smart reply created", description: "Review the classification and suggested reply before sending." });
    } catch (err) {
      toast({ variant: "error", title: "Could not create smart reply", description: err instanceof Error ? err.message : "Create failed." });
    } finally {
      setCreating(false);
    }
  }

  async function approve(reply: SmartReply) {
    const confirmed = window.confirm("Approve and send this smart reply?");
    if (!confirmed) return;
    setSending(reply.id);
    try {
      const sent = await api.smartReplies.approveSend(reply.id, { edited_body: edits[reply.id] ?? reply.edited_body ?? reply.suggested_body });
      setData(replies.map((item) => (item.id === reply.id ? sent : item)));
      toast({ variant: "success", title: "Reply approved", description: sent.sent_at ? "The reply was sent." : "The reply was approved for sending." });
    } catch (err) {
      toast({ variant: "error", title: "Approval failed", description: err instanceof Error ? err.message : "Unable to approve smart reply." });
    } finally {
      setSending(null);
    }
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Smart replies"
        title="Classify inbound investor replies and approve responses."
        description="Review each suggested response, edit the copy, and explicitly approve send when it is ready."
      />

      <div className="grid gap-6 xl:grid-cols-[0.85fr_1.15fr]">
        <Panel>
          <h3 className="font-display text-2xl font-bold text-forest">Classify a reply</h3>
          <form className="mt-5 space-y-4" onSubmit={createReply}>
            <Field label="From email">
              <Input type="email" value={fromEmail} onChange={(event) => setFromEmail(event.target.value)} placeholder="partner@fund.com" />
            </Field>
            <Field label="Subject">
              <Input value={subject} onChange={(event) => setSubject(event.target.value)} placeholder="Re: Fundraise AI intro" />
            </Field>
            <Field label="Classification">
              <Select value={classification} onChange={(event) => setClassification(event.target.value as SmartReplyClassification)} options={classifications.map((item) => ({ value: item, label: titleize(item) }))} />
            </Field>
            <Field label="Inbound message">
              <Textarea className="min-h-40" value={inboundBody} onChange={(event) => setInboundBody(event.target.value)} required />
            </Field>
            <Field label="Suggested response">
              <Textarea className="min-h-40" value={draftBody} onChange={(event) => setDraftBody(event.target.value)} placeholder="Optional edited response. If blank, the backend can classify from inbound context." />
            </Field>
            <Button type="submit" disabled={creating}>
              {creating ? <Spinner label="Creating" /> : <><MessageSquareReply className="h-4 w-4" /> Create smart reply</>}
            </Button>
          </form>
        </Panel>

        <div>
          {loading ? <LoadingState label="Loading smart replies" /> : null}
          {error ? <ErrorState message={error} onRetry={refresh} /> : null}
          {!loading && !error && !replies.length ? (
            <EmptyState title="No smart replies yet" description="Inbound investor messages and their suggested responses will appear here when real reply data is available." />
          ) : null}

          {!loading && !error && replies.length ? (
            <div className="space-y-5">
              <Panel>
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <h3 className="font-display text-2xl font-bold text-forest">Replies waiting</h3>
                    <p className="text-sm text-muted-foreground">{waiting.length} replies need review or approval.</p>
                  </div>
                  <Badge variant="gold">{replies.length} total</Badge>
                </div>
              </Panel>

              {replies.map((reply) => {
                const editedBody = edits[reply.id] ?? reply.edited_body ?? reply.suggested_body;
                return (
                  <Panel key={reply.id} interactive>
                    <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                      <div>
                        <div className="flex flex-wrap gap-2">
                          <Badge variant="gold">{titleize(String(reply.classification))}</Badge>
                          {reply.status ? <Badge variant="outline">{titleize(reply.status)}</Badge> : null}
                        </div>
                        <h4 className="mt-3 font-display text-2xl font-bold text-forest">{reply.subject || "Investor reply"}</h4>
                        <p className="mt-1 text-sm text-muted-foreground">{reply.from_name || reply.from_email || "Unknown sender"}</p>
                      </div>
                      <div className="min-w-32">
                        <div className="mb-2 flex justify-between text-xs">
                          <span className="font-semibold text-forest">Confidence</span>
                          <span className="text-muted-foreground">{scorePercent(reply.confidence)}%</span>
                        </div>
                        <Progress value={scorePercent(reply.confidence)} />
                      </div>
                    </div>

                    {reply.inbound_body ? (
                      <div className="mt-4 rounded-2xl bg-white/55 p-4">
                        <p className="text-xs font-bold uppercase tracking-[0.18em] text-gold">Inbound</p>
                        <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-muted-foreground">{reply.inbound_body}</p>
                      </div>
                    ) : null}

                    <Field label="Editable reply">
                      <Textarea className="mt-4 min-h-44" value={editedBody} onChange={(event) => setEdits((current) => ({ ...current, [reply.id]: event.target.value }))} />
                    </Field>

                    <div className="mt-4 flex flex-wrap gap-2">
                      <Button variant="gold" onClick={() => approve(reply)} disabled={sending === reply.id || reply.status === "sent"}>
                        {sending === reply.id ? <Spinner label="Sending" /> : <><Send className="h-4 w-4" /> Approve Send</>}
                      </Button>
                      {reply.status === "sent" ? <Badge variant="sage"><Check className="mr-1 h-3 w-3" /> Sent</Badge> : null}
                    </div>
                  </Panel>
                );
              })}
            </div>
          ) : null}
        </div>
      </div>
    </div>
  );
}
