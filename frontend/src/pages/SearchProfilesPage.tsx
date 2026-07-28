import { useCallback } from "react";
import { Link } from "react-router-dom";
import { Edit3, Layers3, Plus, Trash2 } from "lucide-react";
import { api } from "../lib/api";
import { titleize } from "../lib/utils";
import { Badge, Button, useToast } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

export function SearchProfilesPage() {
  const { toast } = useToast();
  const load = useCallback(() => api.searchProfiles.list(), []);
  const { data, loading, error, refresh, setData } = useResource(load);
  const profiles = data ?? [];

  async function remove(id: string) {
    const next = profiles.filter((profile) => profile.id !== id);
    setData(next);
    try {
      await api.searchProfiles.remove(id);
      toast({ variant: "success", title: "Search removed", description: "The saved investor search profile was archived from your workspace." });
    } catch (err) {
      setData(profiles);
      toast({ variant: "error", title: "Could not remove search", description: err instanceof Error ? err.message : "Delete failed." });
    }
  }

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow="Investor sourcing"
        title="Saved searches for investor sourcing."
        description="Create and reuse investor criteria before reviewing a sourcing plan. Sourcing only starts after you confirm the plan."
        action={
          <Link to="/searches/new">
            <Button variant="gold">
              <Plus className="h-4 w-4" /> New search
            </Button>
          </Link>
        }
      />

      {loading ? <LoadingState label="Loading saved searches" /> : null}
      {error ? <ErrorState message={error} onRetry={refresh} /> : null}
      {!loading && !error && !profiles.length ? (
        <EmptyState
          title="No search profiles yet"
          description="Define your ideal investors by stage, geography, sector, thesis, check size, and exclusion rules before previewing a plan."
          action={
            <Link to="/searches/new">
              <Button>Create Search</Button>
            </Link>
          }
        />
      ) : null}

      {!loading && !error && profiles.length ? (
        <div className="grid gap-5 xl:grid-cols-2">
          {profiles.map((profile) => (
            <Panel key={profile.id} interactive>
              <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Badge variant={profile.status === "archived" ? "outline" : "gold"}>{titleize(profile.status ?? "draft")}</Badge>
                    <Badge variant="sage">{(profile.investor_types ?? []).length || 0} investor types</Badge>
                  </div>
                  <h3 className="mt-3 font-display text-3xl font-bold text-forest">{profile.name}</h3>
                  <p className="mt-2 line-clamp-3 text-sm leading-6 text-muted-foreground">
                    {profile.description || profile.thesis || "No thesis summary captured yet."}
                  </p>
                </div>
                <div className="grid h-14 w-14 shrink-0 place-items-center rounded-3xl bg-sage text-forest">
                  <Layers3 className="h-7 w-7" />
                </div>
              </div>

              <div className="mt-5 flex flex-wrap gap-2">
                {(profile.stages ?? []).slice(0, 4).map((stage) => (
                  <Badge key={stage} variant="sage">{titleize(stage)}</Badge>
                ))}
                {(profile.sectors ?? []).slice(0, 5).map((sector) => (
                  <Badge key={sector} variant="outline">{sector}</Badge>
                ))}
                {(profile.geographies ?? []).slice(0, 4).map((geo) => (
                  <Badge key={geo} variant="outline">{geo}</Badge>
                ))}
              </div>

              <div className="mt-5 grid gap-3 rounded-2xl bg-white/55 p-4 text-sm md:grid-cols-2">
                <div>
                  <p className="font-semibold text-forest">Keywords</p>
                  <p className="mt-1 text-muted-foreground">{(profile.keywords ?? []).length ? profile.keywords.join(", ") : "None specified"}</p>
                </div>
                <div>
                  <p className="font-semibold text-forest">Excluded domains</p>
                  <p className="mt-1 text-muted-foreground">{(profile.exclude_domains ?? []).length ? profile.exclude_domains.join(", ") : "None specified"}</p>
                </div>
              </div>

              <div className="mt-5 flex flex-wrap gap-2">
                <Link to={`/searches/${profile.id}`}>
                  <Button>
                    <Edit3 className="h-4 w-4" /> Edit / Preview
                  </Button>
                </Link>
                <Button variant="outline" onClick={() => remove(profile.id)}>
                  <Trash2 className="h-4 w-4" /> Remove
                </Button>
              </div>
            </Panel>
          ))}
        </div>
      ) : null}
    </div>
  );
}
