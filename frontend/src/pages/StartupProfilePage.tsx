import { FormEvent, useCallback, useEffect, useState } from "react";
import { FileUp, Save, Sparkles } from "lucide-react";
import { api } from "../lib/api";
import type { Startup, StartupStage } from "../types";
import { titleize } from "../lib/utils";
import { Button, Input, Label, Select, Spinner, Textarea, useToast } from "../components/ui";
import { EmptyState, ErrorState, Field, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

const stages: StartupStage[] = ["idea", "pre_seed", "seed", "series_a", "series_b", "series_c", "growth", "other"];

const blankStartup: Partial<Startup> = {
  name: "",
  founder: "",
  website: "",
  product_description: "",
  stage: "pre_seed",
  geography: "",
  sectors: [],
  funding_amount: null,
  funding_currency: "USD",
  business_model: "",
  traction: "",
  team: "",
  competitors: "",
};

export function StartupProfilePage() {
  const { toast } = useToast();
  const load = useCallback(() => api.startup.getMine(), []);
  const { data, loading, error, refresh } = useResource(load);
  const [form, setForm] = useState<Partial<Startup>>(blankStartup);
  const [sectors, setSectors] = useState("");
  const [saving, setSaving] = useState(false);
  const [summarizing, setSummarizing] = useState(false);
  const [uploading, setUploading] = useState<string | null>(null);

  useEffect(() => {
    if (data) {
      setForm({ ...blankStartup, ...data });
      setSectors((data.sectors ?? []).join(", "));
    }
  }, [data]);

  function update<K extends keyof Startup>(key: K, value: Startup[K]) {
    setForm((current) => ({ ...current, [key]: value }));
  }

  async function onSave(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    try {
      const saved = await api.startup.save({
        ...form,
        funding_amount: form.funding_amount ? Number(form.funding_amount) : null,
        sectors: sectors.split(",").map((sector) => sector.trim()).filter(Boolean),
      });
      setForm(saved);
      toast({ variant: "success", title: "Startup profile saved", description: "Your investor matching inputs are up to date." });
    } catch (err) {
      toast({ variant: "error", title: "Save failed", description: err instanceof Error ? err.message : "Unable to save profile." });
    } finally {
      setSaving(false);
    }
  }

  async function upload(kind: "pitch_deck" | "one_pager", file?: File) {
    if (!file) return;
    setUploading(kind);
    try {
      const saved = await api.startup.upload(kind, file);
      setForm(saved);
      toast({ variant: "success", title: "File uploaded", description: `${file.name} is attached to your profile.` });
    } catch (err) {
      toast({ variant: "error", title: "Upload failed", description: err instanceof Error ? err.message : "Unable to upload file." });
    } finally {
      setUploading(null);
    }
  }

  async function summarize() {
    setSummarizing(true);
    try {
      const saved = await api.startup.summarize();
      setForm(saved);
      toast({ variant: "success", title: "AI summary refreshed", description: "The latest profile signals have been summarized." });
    } catch (err) {
      toast({ variant: "error", title: "Summary failed", description: err instanceof Error ? err.message : "Unable to summarize startup." });
    } finally {
      setSummarizing(false);
    }
  }

  if (loading) return <LoadingState label="Loading startup profile" />;
  if (error) return <ErrorState message={error} onRetry={refresh} />;

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Startup profile"
        title="Tell FundRaise AI what matters about your company."
        description="These fields power discovery queries, semantic matching, pipeline recommendations, and personalized outreach."
        action={
          <Button variant="gold" onClick={summarize} disabled={summarizing}>
            {summarizing ? <Spinner label="Summarizing" /> : <><Sparkles className="h-4 w-4" /> Refresh AI summary</>}
          </Button>
        }
      />

      {!data ? (
        <EmptyState
          title="Create your first startup profile"
          description="Fill out the form below and save it to unlock discovery, matching, and recommendations."
        />
      ) : null}

      <form className="mt-6 grid gap-6 xl:grid-cols-[1.2fr_0.8fr]" onSubmit={onSave}>
        <Panel className="space-y-5">
          <div className="grid gap-4 md:grid-cols-2">
            <Field label="Startup name">
              <Input value={form.name ?? ""} onChange={(event) => update("name", event.target.value)} required />
            </Field>
            <Field label="Founder">
              <Input value={form.founder ?? ""} onChange={(event) => update("founder", event.target.value)} required />
            </Field>
            <Field label="Website">
              <Input type="url" value={form.website ?? ""} onChange={(event) => update("website", event.target.value)} placeholder="https://example.com" />
            </Field>
            <Field label="Stage">
              <Select
                value={form.stage ?? "pre_seed"}
                onChange={(event) => update("stage", event.target.value as StartupStage)}
                options={stages.map((stage) => ({ value: stage, label: titleize(stage) }))}
              />
            </Field>
            <Field label="Geography">
              <Input value={form.geography ?? ""} onChange={(event) => update("geography", event.target.value)} placeholder="US, UK, Europe" required />
            </Field>
            <Field label="Sectors">
              <Input value={sectors} onChange={(event) => setSectors(event.target.value)} placeholder="AI, fintech, climate" />
            </Field>
            <Field label="Funding amount">
              <Input
                type="number"
                min="0"
                value={form.funding_amount ?? ""}
                onChange={(event) => update("funding_amount", event.target.value ? Number(event.target.value) : null)}
              />
            </Field>
            <Field label="Currency">
              <Input value={form.funding_currency ?? "USD"} onChange={(event) => update("funding_currency", event.target.value.toUpperCase())} />
            </Field>
          </div>

          <Field label="Product description">
            <Textarea
              value={form.product_description ?? ""}
              onChange={(event) => update("product_description", event.target.value)}
              required
              placeholder="What you build, who it serves, and why now."
            />
          </Field>
          <Field label="Business model">
            <Textarea value={form.business_model ?? ""} onChange={(event) => update("business_model", event.target.value)} />
          </Field>
          <Field label="Traction">
            <Textarea value={form.traction ?? ""} onChange={(event) => update("traction", event.target.value)} />
          </Field>
          <Field label="Team">
            <Textarea value={form.team ?? ""} onChange={(event) => update("team", event.target.value)} />
          </Field>
          <Field label="Competitors">
            <Textarea value={form.competitors ?? ""} onChange={(event) => update("competitors", event.target.value)} />
          </Field>

          <Button type="submit" size="lg" disabled={saving}>
            {saving ? <Spinner label="Saving" /> : <><Save className="h-4 w-4" /> Save profile</>}
          </Button>
        </Panel>

        <div className="space-y-6">
          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">Document uploads</h3>
            <p className="mt-1 text-sm text-muted-foreground">Attach decks or one-pagers for richer AI summaries and match explanations.</p>
            <div className="mt-5 grid gap-4">
              <Label className="block rounded-2xl border border-dashed border-primary/25 bg-white/45 p-4">
                <span className="mb-2 flex items-center gap-2">
                  <FileUp className="h-4 w-4" /> Pitch deck
                </span>
                <Input type="file" accept=".pdf,.ppt,.pptx,.doc,.docx" onChange={(event) => upload("pitch_deck", event.target.files?.[0])} />
                <span className="mt-2 block text-xs text-muted-foreground">{uploading === "pitch_deck" ? "Uploading..." : form.pitch_deck_path ?? "No pitch deck attached"}</span>
              </Label>
              <Label className="block rounded-2xl border border-dashed border-primary/25 bg-white/45 p-4">
                <span className="mb-2 flex items-center gap-2">
                  <FileUp className="h-4 w-4" /> One-pager
                </span>
                <Input type="file" accept=".pdf,.doc,.docx,.png,.jpg,.jpeg" onChange={(event) => upload("one_pager", event.target.files?.[0])} />
                <span className="mt-2 block text-xs text-muted-foreground">{uploading === "one_pager" ? "Uploading..." : form.one_pager_path ?? "No one-pager attached"}</span>
              </Label>
            </div>
          </Panel>

          <Panel>
            <h3 className="font-display text-2xl font-bold text-forest">AI summary</h3>
            {form.ai_summary ? (
              <div className="mt-4 space-y-4">
                <p className="rounded-2xl bg-sage/60 p-4 text-sm leading-6 text-forest">
                  {form.ai_summary.one_liner ?? "AI summary generated from your startup profile."}
                </p>
                {Object.entries(form.ai_summary).map(([key, value]) =>
                  key === "one_liner" ? null : (
                    <div key={key}>
                      <p className="text-xs font-bold uppercase tracking-[0.18em] text-gold">{titleize(key)}</p>
                      <p className="mt-1 text-sm text-muted-foreground">{Array.isArray(value) ? value.join(", ") : String(value)}</p>
                    </div>
                  ),
                )}
              </div>
            ) : (
              <EmptyState
                title="No AI summary yet"
                description="Save a profile and run summary generation to see fundraising readiness, differentiators, risks, and market cues."
              />
            )}
          </Panel>
        </div>
      </form>
    </div>
  );
}
