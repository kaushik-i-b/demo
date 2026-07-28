import { FormEvent, useCallback, useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { Eye, Save } from "lucide-react";
import { api } from "../lib/api";
import { titleize } from "../lib/utils";
import type { InvestorType, SearchProfile, StartupStage } from "../types";
import { Button, Input, Select, Spinner, Textarea, useToast } from "../components/ui";
import { ErrorState, Field, LoadingState, PageHeader, Panel } from "./pageUtils";

const investorTypes: InvestorType[] = ["vc", "angel", "angel_group", "accelerator", "incubator", "family_office", "corporate", "unknown"];
const stages: StartupStage[] = ["idea", "pre_seed", "seed", "series_a", "series_b", "series_c", "growth", "other"];

const blankProfile: Partial<SearchProfile> = {
  name: "",
  description: "",
  status: "draft",
  investor_types: ["vc"],
  stages: ["pre_seed", "seed"],
  geographies: [],
  sectors: [],
  check_size_min: null,
  check_size_max: null,
  currency: "USD",
  recent_activity: "",
  accepts_cold_applications: null,
  lead_or_follow_on: "both",
  thesis: "",
  keywords: [],
  exclude_keywords: [],
  exclude_domains: [],
  max_depth: 2,
  max_domains: 50,
};

function toList(value: string): string[] {
  return value
    .split(",")
    .map((item) => item.trim())
    .filter(Boolean);
}

function fromList(value?: string[]): string {
  return (value ?? []).join(", ");
}

export function SearchBuilderPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { toast } = useToast();
  const [form, setForm] = useState<Partial<SearchProfile>>(blankProfile);
  const [geographies, setGeographies] = useState("");
  const [sectors, setSectors] = useState("");
  const [keywords, setKeywords] = useState("");
  const [excludeKeywords, setExcludeKeywords] = useState("");
  const [excludeDomains, setExcludeDomains] = useState("");
  const [loading, setLoading] = useState(Boolean(id));
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const [previewing, setPreviewing] = useState(false);

  const load = useCallback(async () => {
    if (!id) return;
    setLoading(true);
    setError("");
    try {
      const profile = await api.searchProfiles.get(id);
      setForm({ ...blankProfile, ...profile });
      setGeographies(fromList(profile.geographies));
      setSectors(fromList(profile.sectors));
      setKeywords(fromList(profile.keywords));
      setExcludeKeywords(fromList(profile.exclude_keywords));
      setExcludeDomains(fromList(profile.exclude_domains));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load search profile.");
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    void load();
  }, [load]);

  function update(key: keyof SearchProfile, value: unknown) {
    setForm((current) => ({ ...current, [key]: value }));
  }

  function checkedList<T extends string>(key: keyof SearchProfile, value: T, checked: boolean) {
    const current = new Set((form[key] as T[] | undefined) ?? []);
    if (checked) current.add(value);
    else current.delete(value);
    update(key, Array.from(current));
  }

  function payload(): Partial<SearchProfile> {
    return {
      ...form,
      geographies: toList(geographies),
      sectors: toList(sectors),
      keywords: toList(keywords),
      exclude_keywords: toList(excludeKeywords),
      exclude_domains: toList(excludeDomains).map((domain) => domain.replace(/^https?:\/\//, "").replace(/\/.*$/, "")),
      check_size_min: form.check_size_min === undefined || form.check_size_min === null ? null : Number(form.check_size_min),
      check_size_max: form.check_size_max === undefined || form.check_size_max === null ? null : Number(form.check_size_max),
      max_depth: form.max_depth === undefined || form.max_depth === null ? null : Number(form.max_depth),
      max_domains: form.max_domains === undefined || form.max_domains === null ? null : Number(form.max_domains),
    };
  }

  async function saveProfile(): Promise<SearchProfile> {
    // Ensure a startup exists and is linked before create/update.
    const startup = await api.startup.getMine();
    if (!startup?.id) {
      throw new Error("Create your startup profile first, then build an investor search.");
    }
    const body = { ...payload(), startup_id: startup.id };
    const saved = body.id ? await api.searchProfiles.update(body.id, body) : await api.searchProfiles.create(body);
    setForm({ ...blankProfile, ...saved });
    return saved;
  }

  async function onSave(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    try {
      const saved = await saveProfile();
      toast({ variant: "success", title: "Search saved", description: `${saved.name} is ready for plan preview.` });
      if (!id) navigate(`/searches/${saved.id}`, { replace: true });
    } catch (err) {
      toast({ variant: "error", title: "Save failed", description: err instanceof Error ? err.message : "Unable to save search." });
    } finally {
      setSaving(false);
    }
  }

  async function previewPlan() {
    setPreviewing(true);
    try {
      const saved = await saveProfile();
      const plan = await api.sourcing.plan({ search_profile_id: saved.id });
      const job = plan.job_id
        ? await api.sourcing.getJob(plan.job_id)
        : await api.sourcing.createJob({ search_profile_id: saved.id, plan });
      window.sessionStorage.setItem(`sourcing_plan_${job.id}`, JSON.stringify(plan));
      toast({ variant: "success", title: "Plan ready", description: "Review the sources and rules before starting sourcing." });
      navigate(`/sourcing/${job.id}/plan`, { state: { plan, job } });
    } catch (err) {
      toast({ variant: "error", title: "Plan preview failed", description: err instanceof Error ? err.message : "Unable to preview the sourcing plan." });
    } finally {
      setPreviewing(false);
    }
  }

  if (loading) return <LoadingState label="Loading search builder" />;
  if (error) return <ErrorState message={error} onRetry={load} />;

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Search builder"
        title={id ? "Edit ideal investor criteria." : "Define your ideal investors."}
        description="Capture the sourcing brief, exclusion rules, and crawl limits. Saving or previewing a plan does not start scraping."
      />

      <form className="grid gap-6 xl:grid-cols-[1.15fr_0.85fr]" onSubmit={onSave}>
        <Panel className="space-y-5">
          <div className="grid gap-4 md:grid-cols-2">
            <Field label="Search name">
              <Input value={form.name ?? ""} onChange={(event) => update("name", event.target.value)} required placeholder="Seed AI infrastructure funds" />
            </Field>
            <Field label="Currency">
              <Input value={form.currency ?? "USD"} onChange={(event) => update("currency", event.target.value.toUpperCase())} />
            </Field>
          </div>

          <Field label="Description">
            <Textarea value={form.description ?? ""} onChange={(event) => update("description", event.target.value)} placeholder="A short label for when this search should be used." />
          </Field>

          <div className="grid gap-5 md:grid-cols-2">
            <Field label="Investor types">
              <div className="grid gap-2 rounded-2xl bg-white/55 p-4 sm:grid-cols-2">
                {investorTypes.map((type) => (
                  <label key={type} className="flex items-center gap-2 text-sm font-semibold text-forest">
                    <input
                      type="checkbox"
                      checked={((form.investor_types as InvestorType[] | undefined) ?? []).includes(type)}
                      onChange={(event) => checkedList("investor_types", type, event.target.checked)}
                    />
                    {titleize(type)}
                  </label>
                ))}
              </div>
            </Field>
            <Field label="Stages">
              <div className="grid gap-2 rounded-2xl bg-white/55 p-4 sm:grid-cols-2">
                {stages.map((stage) => (
                  <label key={stage} className="flex items-center gap-2 text-sm font-semibold text-forest">
                    <input
                      type="checkbox"
                      checked={((form.stages as StartupStage[] | undefined) ?? []).includes(stage)}
                      onChange={(event) => checkedList("stages", stage, event.target.checked)}
                    />
                    {titleize(stage)}
                  </label>
                ))}
              </div>
            </Field>
          </div>

          <div className="grid gap-4 md:grid-cols-2">
            <Field label="Geography">
              <Input value={geographies} onChange={(event) => setGeographies(event.target.value)} placeholder="US, UK, Europe" />
            </Field>
            <Field label="Sectors">
              <Input value={sectors} onChange={(event) => setSectors(event.target.value)} placeholder="AI, fintech, climate" />
            </Field>
            <Field label="Minimum cheque">
              <Input type="number" min="0" value={form.check_size_min ?? ""} onChange={(event) => update("check_size_min", event.target.value ? Number(event.target.value) : null)} />
            </Field>
            <Field label="Maximum cheque">
              <Input type="number" min="0" value={form.check_size_max ?? ""} onChange={(event) => update("check_size_max", event.target.value ? Number(event.target.value) : null)} />
            </Field>
          </div>

          <Field label="Investment thesis">
            <Textarea value={form.thesis ?? ""} onChange={(event) => update("thesis", event.target.value)} placeholder="What investment behavior, thesis, or portfolio pattern makes an investor ideal?" />
          </Field>

          <Field label="Recent activity signals">
            <Textarea value={form.recent_activity ?? ""} onChange={(event) => update("recent_activity", event.target.value)} placeholder="Recent fund closes, new partner hires, AI investments in the past 12 months..." />
          </Field>
        </Panel>

        <div className="space-y-6">
          <Panel className="space-y-5">
            <h3 className="font-display text-2xl font-bold text-forest">Application and role fit</h3>
            <Field label="Cold applications">
              <Select
                value={form.accepts_cold_applications === null || form.accepts_cold_applications === undefined ? "unknown" : form.accepts_cold_applications ? "yes" : "no"}
                onChange={(event) => update("accepts_cold_applications", event.target.value === "unknown" ? null : event.target.value === "yes")}
                options={[
                  { value: "unknown", label: "No preference" },
                  { value: "yes", label: "Accepts cold applications" },
                  { value: "no", label: "Warm intro only" },
                ]}
              />
            </Field>
            <Field label="Lead / follow-on">
              <Select
                value={form.lead_or_follow_on ?? "both"}
                onChange={(event) => update("lead_or_follow_on", event.target.value)}
                options={[
                  { value: "lead", label: "Lead investor" },
                  { value: "follow_on", label: "Follow-on investor" },
                  { value: "both", label: "Lead or follow-on" },
                ]}
              />
            </Field>
          </Panel>

          <Panel className="space-y-5">
            <h3 className="font-display text-2xl font-bold text-forest">Keywords and excludes</h3>
            <Field label="Required / positive keywords">
              <Input value={keywords} onChange={(event) => setKeywords(event.target.value)} placeholder="AI infrastructure, devtools, seed" />
            </Field>
            <Field label="Exclude keywords">
              <Input value={excludeKeywords} onChange={(event) => setExcludeKeywords(event.target.value)} placeholder="crypto, public equities" />
            </Field>
            <Field label="Exclude domains">
              <Textarea value={excludeDomains} onChange={(event) => setExcludeDomains(event.target.value)} placeholder="example.com, jobs.example.com" />
            </Field>
          </Panel>

          <Panel className="space-y-5">
            <h3 className="font-display text-2xl font-bold text-forest">Sourcing limits</h3>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Max crawl depth">
                <Input type="number" min="1" value={form.max_depth ?? ""} onChange={(event) => update("max_depth", event.target.value ? Number(event.target.value) : null)} />
              </Field>
              <Field label="Max domains">
                <Input type="number" min="1" value={form.max_domains ?? ""} onChange={(event) => update("max_domains", event.target.value ? Number(event.target.value) : null)} />
              </Field>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button type="submit" disabled={saving || previewing}>
                {saving ? <Spinner label="Saving" /> : <><Save className="h-4 w-4" /> Save</>}
              </Button>
              <Button type="button" variant="gold" onClick={previewPlan} disabled={saving || previewing}>
                {previewing ? <Spinner label="Previewing" /> : <><Eye className="h-4 w-4" /> Preview Plan</>}
              </Button>
            </div>
          </Panel>
        </div>
      </form>
    </div>
  );
}
