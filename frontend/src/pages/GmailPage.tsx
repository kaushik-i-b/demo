import { FormEvent, useCallback, useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { CheckCircle2, Mail, Send, Settings2 } from "lucide-react";
import { api } from "../lib/api";
import type { EmailDraft, GmailStatus } from "../types";
import { Badge, Button, Input, Spinner, Textarea, useToast } from "../components/ui";
import { EmptyState, ErrorState, Field, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

export function GmailPage() {
  const { toast } = useToast();
  const [searchParams, setSearchParams] = useSearchParams();
  const loadStatus = useCallback(() => api.gmail.status(), []);
  const { data: status, loading, error, refresh, setData } = useResource(loadStatus);
  const [recipientEmail, setRecipientEmail] = useState("");
  const [recipientName, setRecipientName] = useState("");
  const [subject, setSubject] = useState("");
  const [body, setBody] = useState("");
  const [draft, setDraft] = useState<EmailDraft | null>(null);
  const [existingDraftId, setExistingDraftId] = useState("");
  const [connecting, setConnecting] = useState(false);
  const [creating, setCreating] = useState(false);
  const [sending, setSending] = useState(false);
  const [handledCallback, setHandledCallback] = useState(false);

  useEffect(() => {
    const code = searchParams.get("code");
    if (!code || handledCallback) return;
    setHandledCallback(true);
    void (async () => {
      try {
        const nextStatus = await api.gmail.callback({ code, state: searchParams.get("state") ?? undefined });
        setData(nextStatus);
        setSearchParams({}, { replace: true });
        toast({ variant: "success", title: "Gmail connected", description: nextStatus.email ? `Connected as ${nextStatus.email}.` : "Gmail authorization completed." });
      } catch (err) {
        toast({ variant: "error", title: "Gmail callback failed", description: err instanceof Error ? err.message : "Unable to complete Gmail authorization." });
      }
    })();
  }, [handledCallback, searchParams, setData, setSearchParams, toast]);

  async function connectGmail() {
    if (status?.demo_mode) {
      setConnecting(true);
      try {
        const nextStatus = await api.gmail.demoConnect();
        setData(nextStatus);
        toast({
          variant: "success",
          title: "Demo Gmail connected",
          description: nextStatus.email
            ? `Connected as ${nextStatus.email}. Drafts and sends stay local.`
            : "Local demo Gmail workspace is ready.",
        });
      } catch (err) {
        toast({ variant: "error", title: "Demo connect failed", description: err instanceof Error ? err.message : "Unable to connect demo Gmail." });
      } finally {
        setConnecting(false);
      }
      return;
    }
    if (status && status.configured === false) {
      toast({
        variant: "info",
        title: "Gmail not configured",
        description: "Set GMAIL_CLIENT_ID and GMAIL_CLIENT_SECRET on the API, then restart — or enable GMAIL_DEMO_MODE.",
      });
      return;
    }
    setConnecting(true);
    try {
      const result = await api.gmail.authorizeUrl();
      window.location.assign(result.authorize_url);
    } catch (err) {
      toast({ variant: "error", title: "Could not start Gmail auth", description: err instanceof Error ? err.message : "Unable to get authorization URL." });
      setConnecting(false);
    }
  }

  async function createDraft(event: FormEvent) {
    event.preventDefault();
    setCreating(true);
    try {
      const nextDraft = await api.gmail.createDraft({
        recipient_email: recipientEmail || undefined,
        recipient_name: recipientName || undefined,
        subject,
        body,
      });
      setDraft(nextDraft);
      setExistingDraftId(nextDraft.id);
      setSubject(nextDraft.subject);
      setBody(nextDraft.body);
      toast({ variant: "success", title: "Draft created", description: "Review the message before approving send." });
    } catch (err) {
      toast({ variant: "error", title: "Draft failed", description: err instanceof Error ? err.message : "Unable to create Gmail draft." });
    } finally {
      setCreating(false);
    }
  }

  async function approveSend() {
    const id = draft?.id || existingDraftId;
    if (!id) {
      toast({ variant: "info", title: "Draft required", description: "Create or enter a draft id before approving send." });
      return;
    }
    const confirmed = window.confirm(
      status?.demo_mode
        ? "Approve this demo send? No real email will be delivered."
        : "Approve and send this Gmail draft?",
    );
    if (!confirmed) return;
    setSending(true);
    try {
      const sent = await api.gmail.approveSend(id, { subject, body, recipient_email: recipientEmail || undefined });
      setDraft(sent);
      toast({
        variant: "success",
        title: status?.demo_mode ? "Demo send recorded" : "Draft approved",
        description: status?.demo_mode
          ? "Marked as sent locally — no email left the workspace."
          : sent.sent_at
            ? "The message was sent."
            : "The draft was approved for sending.",
      });
    } catch (err) {
      toast({ variant: "error", title: "Send failed", description: err instanceof Error ? err.message : "Unable to approve and send draft." });
    } finally {
      setSending(false);
    }
  }

  const connected = (status as GmailStatus | null)?.connected;
  const configured = status?.configured !== false;
  const demoMode = Boolean(status?.demo_mode);

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Gmail"
        title={demoMode ? "Demo Gmail for local outreach rehearsal." : "Connect Gmail and approve investor drafts."}
        description={
          demoMode
            ? "Connect a local demo inbox, create drafts, and approve sends without Google OAuth or real email delivery."
            : "FundRaise AI creates drafts first. Nothing is sent until you review and approve the draft."
        }
        action={
          <Button variant={connected ? "outline" : "gold"} onClick={connectGmail} disabled={connecting || !configured}>
            {connecting ? (
              <Spinner label="Connecting" />
            ) : (
              <>
                <Mail className="h-4 w-4" />
                {demoMode
                  ? connected
                    ? "Reconnect demo Gmail"
                    : "Connect Demo Gmail"
                  : connected
                    ? "Reconnect Gmail"
                    : "Connect Gmail"}
              </>
            )}
          </Button>
        }
      />

      {loading ? <LoadingState label="Checking Gmail status" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}

      {!loading && !error && !configured ? (
        <Panel>
          <div className="flex items-start gap-4">
            <div className="grid h-12 w-12 place-items-center rounded-2xl bg-gold/20 text-forest">
              <Settings2 className="h-6 w-6" />
            </div>
            <div className="min-w-0 flex-1">
              <h3 className="font-display text-2xl font-bold text-forest">Gmail OAuth is not configured</h3>
              <p className="mt-2 text-sm leading-6 text-muted-foreground">
                {status?.message || "This environment has no Google OAuth client credentials, so Connect Gmail cannot start yet."}
              </p>
              <div className="mt-4 rounded-2xl bg-white/55 p-4 text-sm text-muted-foreground">
                <p className="font-semibold text-forest">Set these on the API host, then restart:</p>
                <ul className="mt-2 list-inside list-disc space-y-1">
                  <li><code>GMAIL_CLIENT_ID</code></li>
                  <li><code>GMAIL_CLIENT_SECRET</code></li>
                  <li><code>GMAIL_REDIRECT_URI</code> (default <code>{status?.redirect_uri || "http://127.0.0.1:8000/gmail"}</code>)</li>
                </ul>
                <p className="mt-3">
                  Or set <code>GMAIL_DEMO_MODE=true</code> for a local demo inbox without Google OAuth.
                </p>
              </div>
            </div>
          </div>
        </Panel>
      ) : null}

      {!loading && !error && configured ? (
        <div className="grid gap-6 xl:grid-cols-[0.75fr_1.25fr]">
          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">Connection status</h3>
            <div className="mt-4 rounded-2xl bg-white/55 p-4">
              <div className="flex items-center gap-2">
                <Badge variant={connected ? "sage" : "outline"}>{connected ? "Connected" : "Not connected"}</Badge>
                {demoMode ? <Badge variant="outline">Demo</Badge> : null}
                {connected ? <CheckCircle2 className="h-4 w-4 text-forest" /> : null}
              </div>
              <p className="mt-3 text-sm text-muted-foreground">
                {connected
                  ? `${demoMode ? "Demo" : "Gmail"} account: ${status?.email ?? "connected workspace account"}`
                  : demoMode
                    ? "Connect demo Gmail to rehearse drafts and approve sends locally."
                    : "Connect Gmail before creating drafts from this page."}
              </p>
              {status?.message ? <p className="mt-2 text-sm text-muted-foreground">{status.message}</p> : null}
            </div>
          </Panel>

          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">Create and approve a draft</h3>
            {!connected ? (
              <div className="mt-4">
                <EmptyState
                  title={demoMode ? "Demo Gmail is not connected" : "Gmail is not connected"}
                  description={
                    demoMode
                      ? "Connect Demo Gmail to draft investor emails and approve local sends."
                      : "Connect Gmail to draft investor emails and approve sends from your workspace."
                  }
                />
              </div>
            ) : (
              <form className="mt-5 space-y-4" onSubmit={createDraft}>
                <div className="grid gap-4 md:grid-cols-2">
                  <Field label="Recipient email">
                    <Input type="email" value={recipientEmail} onChange={(event) => setRecipientEmail(event.target.value)} placeholder="partner@fund.com" required />
                  </Field>
                  <Field label="Recipient name">
                    <Input value={recipientName} onChange={(event) => setRecipientName(event.target.value)} placeholder="Partner name" />
                  </Field>
                </div>
                <Field label="Subject">
                  <Input value={subject} onChange={(event) => setSubject(event.target.value)} required />
                </Field>
                <Field label="Draft body">
                  <Textarea className="min-h-72" value={body} onChange={(event) => setBody(event.target.value)} required />
                </Field>
                <div className="grid gap-4 md:grid-cols-[1fr_auto]">
                  <Field label="Existing draft id">
                    <Input value={existingDraftId} onChange={(event) => setExistingDraftId(event.target.value)} placeholder="Optional draft id returned by Gmail drafts" />
                  </Field>
                  <div className="flex items-end gap-2">
                    <Button type="submit" disabled={creating}>{creating ? <Spinner label="Creating" /> : "Create draft"}</Button>
                    <Button type="button" variant="gold" onClick={approveSend} disabled={sending}>
                      {sending ? <Spinner label="Sending" /> : <><Send className="h-4 w-4" /> Approve Send</>}
                    </Button>
                  </div>
                </div>
                {draft ? (
                  <div className="rounded-2xl bg-sage/55 p-4 text-sm text-muted-foreground">
                    Draft {draft.id} is {draft.status ?? "draft"}. {draft.sent_at ? `Sent ${draft.sent_at}.` : "Review edits above before approving send."}
                    {demoMode && draft.status === "sent" ? " (demo — no real email delivered)" : ""}
                  </div>
                ) : null}
              </form>
            )}
          </Panel>
        </div>
      ) : null}
    </div>
  );
}
