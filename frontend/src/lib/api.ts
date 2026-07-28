import type {
  AdminStats,
  AuthResponse,
  AuthTokens,
  DashboardStats,
  DiscoveredDomain,
  DiscoveryRun,
  DomainBlacklistEntry,
  ID,
  EmailDraft,
  GmailAuthorizeUrl,
  GmailStatus,
  Investor,
  InvestorMatch,
  Job,
  JobType,
  OutreachMessage,
  OutreachType,
  Paginated,
  PipelineActivity,
  PipelineEntry,
  PipelineStatus,
  Recommendation,
  SearchProfile,
  SearchResult,
  SmartReply,
  SourcingEvent,
  SourcingJob,
  SourcingPlan,
  SourcingResult,
  Startup,
  User,
  WorkspaceStatus,
} from "../types";

export const API_URL = import.meta.env.VITE_API_URL ?? "/api/v1";
const TOKEN_KEY = "fundraise_ai_access_token";
const REFRESH_TOKEN_KEY = "fundraise_ai_refresh_token";
const STARTUP_KEY = "fundraise_ai_startup_id";

type QueryValue = string | number | boolean | null | undefined;

export class ApiError extends Error {
  status: number;
  detail: unknown;

  constructor(message: string, status: number, detail?: unknown) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.detail = detail;
  }
}

function queryString(params?: Record<string, QueryValue | QueryValue[]>): string {
  if (!params) return "";
  const search = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (Array.isArray(value)) {
      value.forEach((entry) => entry !== undefined && entry !== null && search.append(key, String(entry)));
    } else if (value !== undefined && value !== null && value !== "") {
      search.set(key, String(value));
    }
  });
  const text = search.toString();
  return text ? `?${text}` : "";
}

function formatDetail(detail: unknown): string {
  if (typeof detail === "string") return detail;
  if (Array.isArray(detail)) {
    return detail
      .map((item) => {
        if (typeof item === "string") return item;
        if (item && typeof item === "object" && "msg" in item) {
          const loc = Array.isArray((item as { loc?: unknown }).loc)
            ? (item as { loc: unknown[] }).loc.join(".")
            : "";
          return `${loc ? `${loc}: ` : ""}${(item as { msg: string }).msg}`;
        }
        return JSON.stringify(item);
      })
      .join("; ");
  }
  if (detail && typeof detail === "object" && "message" in detail) {
    return String((detail as { message: unknown }).message);
  }
  try {
    return JSON.stringify(detail);
  } catch {
    return "Request failed";
  }
}

function getToken(): string | null {
  return window.localStorage.getItem(TOKEN_KEY);
}

async function parseResponse<T>(response: Response): Promise<T> {
  const contentType = response.headers.get("content-type") ?? "";
  const isJson = contentType.includes("application/json");
  const payload = isJson ? await response.json().catch(() => null) : await response.text();

  if (!response.ok) {
    let message = response.statusText || "Request failed";
    if (response.status === 401) {
      message = "Session expired — please sign in again";
    }
    if (typeof payload === "object" && payload) {
      if ("detail" in payload) {
        message = formatDetail((payload as { detail: unknown }).detail);
      } else if ("message" in payload) {
        message = formatDetail((payload as { message: unknown }).message);
        const details = (payload as { details?: unknown }).details;
        if (details) {
          const extra = formatDetail(
            typeof details === "object" && details && "errors" in (details as object)
              ? (details as { errors: unknown }).errors
              : details,
          );
          if (extra && extra !== "{}" && extra !== "[]") {
            message = `${message}: ${extra}`;
          }
        }
      }
    } else if (typeof payload === "string" && payload) {
      const cleaned = payload.replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim();
      if (/rate limit/i.test(cleaned)) {
        message = "Rate limit exceeded";
      } else if (/Exception Group|Traceback/i.test(cleaned)) {
        message = "Server temporarily unavailable — retry in a moment";
      } else {
        message = cleaned.slice(0, 240);
      }
    }
    if (response.status === 401 && /invalid|expired|unauthorized/i.test(message)) {
      message = "Session expired — please sign in again";
    }
    throw new ApiError(message, response.status, payload);
  }

  return payload as T;
}

let refreshInFlight: Promise<string | null> | null = null;

async function refreshAccessToken(): Promise<string | null> {
  const refreshToken = window.localStorage.getItem(REFRESH_TOKEN_KEY);
  if (!refreshToken) return null;
  try {
    const response = await fetch(`${API_URL}/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refresh_token: refreshToken }),
    });
    if (!response.ok) return null;
    const payload = (await response.json()) as {
      access_token?: string;
      refresh_token?: string;
      tokens?: { access_token?: string; refresh_token?: string };
    };
    const access = payload.access_token ?? payload.tokens?.access_token;
    const nextRefresh = payload.refresh_token ?? payload.tokens?.refresh_token ?? refreshToken;
    if (!access) return null;
    tokenStorage.set(access);
    if (nextRefresh) window.localStorage.setItem(REFRESH_TOKEN_KEY, nextRefresh);
    return access;
  } catch {
    return null;
  }
}

async function request<T>(path: string, options: RequestInit = {}, allowRefresh = true): Promise<T> {
  const token = getToken();
  const headers = new Headers(options.headers);
  const isFormData = options.body instanceof FormData;

  if (!headers.has("Content-Type") && !isFormData && options.body !== undefined) {
    headers.set("Content-Type", "application/json");
  }
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  let response: Response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      ...options,
      headers,
    });
  } catch {
    throw new ApiError("Network error — unable to reach the API", 0);
  }

  if (
    response.status === 401 &&
    allowRefresh &&
    !path.startsWith("/auth/login") &&
    !path.startsWith("/auth/register") &&
    !path.startsWith("/auth/refresh")
  ) {
    refreshInFlight = refreshInFlight ?? refreshAccessToken().finally(() => {
      refreshInFlight = null;
    });
    const nextToken = await refreshInFlight;
    if (nextToken) {
      return request<T>(path, options, false);
    }
    tokenStorage.clear();
  }

  return parseResponse<T>(response);
}

function unwrapList<T>(payload: T[] | Paginated<T> | { results?: T[]; data?: T[]; columns?: Record<string, T[]> }): T[] {
  if (Array.isArray(payload)) return payload;
  if ("items" in payload && Array.isArray(payload.items)) return payload.items;
  if ("results" in payload && Array.isArray(payload.results)) return payload.results;
  if ("data" in payload && Array.isArray(payload.data)) return payload.data;
  if ("columns" in payload && payload.columns) {
    return Object.values(payload.columns).flat();
  }
  return [];
}

function mapInvestorSearchResult(item: Record<string, unknown>): SearchResult {
  const geographies = Array.isArray(item.geographies) ? (item.geographies as string[]) : [];
  const sectors = Array.isArray(item.sectors) ? (item.sectors as string[]) : [];
  const subtitleBits = [
    geographies.slice(0, 3).join(", "),
    sectors.slice(0, 3).join(", "),
  ].filter(Boolean);
  const description = typeof item.description === "string" ? item.description.trim() : "";
  return {
    id: String(item.id),
    type: "investor",
    title: String(item.name ?? "Investor"),
    subtitle: subtitleBits.join(" · ") || (typeof item.domain === "string" ? item.domain : undefined),
    snippet: description ? (description.length > 280 ? `${description.slice(0, 277).trimEnd()}...` : description) : undefined,
    score: typeof item.confidence_score === "number" ? item.confidence_score : undefined,
    url: `/investors/${item.id}`,
  };
}

function mapStartupSearchResult(item: Record<string, unknown>): SearchResult {
  const sectors = Array.isArray(item.sectors) ? (item.sectors as string[]).slice(0, 3).join(", ") : "";
  const subtitle = [item.stage, item.geography, sectors].filter(Boolean).map(String).join(" · ") || undefined;
  return {
    id: String(item.id),
    type: "startup",
    title: String(item.name ?? "Startup"),
    subtitle,
    url: "/startup",
  };
}

function normalizeAuth(payload: AuthResponse | AuthTokens): AuthTokens {
  if ("tokens" in payload && payload.tokens) {
    return {
      access_token: payload.tokens.access_token,
      refresh_token: payload.tokens.refresh_token,
      token_type: payload.tokens.token_type ?? "bearer",
      user: payload.user,
    };
  }
  return payload as AuthTokens;
}

export const tokenStorage = {
  key: TOKEN_KEY,
  get: getToken,
  set(token: string) {
    window.localStorage.setItem(TOKEN_KEY, token);
  },
  setRefresh(token: string) {
    window.localStorage.setItem(REFRESH_TOKEN_KEY, token);
  },
  getRefresh(): string | null {
    return window.localStorage.getItem(REFRESH_TOKEN_KEY);
  },
  clear() {
    window.localStorage.removeItem(TOKEN_KEY);
    window.localStorage.removeItem(REFRESH_TOKEN_KEY);
  },
};

export const startupStorage = {
  get(): string | null {
    return window.localStorage.getItem(STARTUP_KEY);
  },
  set(id: string) {
    window.localStorage.setItem(STARTUP_KEY, id);
  },
  clear() {
    window.localStorage.removeItem(STARTUP_KEY);
  },
};

async function requireStartupId(): Promise<string> {
  const existing = startupStorage.get();
  if (existing) return existing;
  const mine = await api.startup.getMine();
  if (!mine?.id) {
    throw new ApiError("Create a startup profile first", 400);
  }
  startupStorage.set(String(mine.id));
  return String(mine.id);
}

export const api = {
  auth: {
    async login(email: string, password: string): Promise<AuthTokens> {
      const payload = await request<AuthResponse>("/auth/login", {
        method: "POST",
        body: JSON.stringify({ email, password }),
      });
      return normalizeAuth(payload);
    },
    async register(payload: { email: string; password: string; full_name: string }): Promise<AuthTokens> {
      const result = await request<AuthResponse>("/auth/register", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      return normalizeAuth(result);
    },
    me(): Promise<User> {
      return request<User>("/auth/me");
    },
  },

  dashboard: {
    async get(): Promise<DashboardStats> {
      const startupId = startupStorage.get();
      const raw = await request<Record<string, unknown>>(
        `/dashboard/overview${queryString({ startup_id: startupId })}`,
      );
      return normalizeDashboard(raw);
    },
  },

  workspace: {
    async status(): Promise<WorkspaceStatus> {
      const raw = await request<Record<string, unknown>>("/workspace/status");
      const running = Array.isArray(raw.running_jobs)
        ? (raw.running_jobs as Record<string, unknown>[]).map(fromBackendSourcingJob)
        : [];
      const strongest = Array.isArray(raw.strongest_matches)
        ? (raw.strongest_matches as Record<string, unknown>[]).map((item) =>
            fromBackendSourcingResult({
              id: item.match_id ?? item.id ?? item.investor_id,
              investor_id: item.investor_id,
              match_score: item.score,
              score: item.score,
              name: item.investor_name ?? item.name,
              action: "none",
              evidence: {},
              source_urls: [],
              confidence: 0,
              verification_status: "verified",
            }),
          )
        : [];
      const discoveries = Array.isArray(raw.recent_discoveries)
        ? (raw.recent_discoveries as Record<string, unknown>[]).map((item, index) =>
            fromBackendSourcingResult({
              id: item.id ?? `${item.domain ?? "discovery"}-${index}`,
              name: item.title ?? item.name ?? item.domain ?? "Discovered domain",
              domain: item.domain,
              website: item.url ?? item.website,
              evidence: {},
              source_urls: item.url ? [String(item.url)] : [],
              match_score: 0,
              confidence: 0,
              verification_status: String(item.status ?? "pending"),
              action: "none",
            }),
          )
        : [];
      return {
        ...(raw as unknown as WorkspaceStatus),
        running_jobs: running,
        strongest_matches: strongest,
        recent_discoveries: discoveries,
      };
    },
  },

  searchProfiles: {
    create(payload: Partial<SearchProfile>): Promise<SearchProfile> {
      return (async () => {
        const body = await toBackendSearchProfile(payload);
        const created = await request<Record<string, unknown>>("/search-profiles", {
          method: "POST",
          body: JSON.stringify(body),
        });
        return fromBackendSearchProfile(created);
      })();
    },
    update(id: ID, payload: Partial<SearchProfile>): Promise<SearchProfile> {
      return (async () => {
        const body = await toBackendSearchProfile(payload, { forUpdate: true });
        const updated = await request<Record<string, unknown>>(`/search-profiles/${id}`, {
          method: "PATCH",
          body: JSON.stringify(body),
        });
        return fromBackendSearchProfile(updated);
      })();
    },
    async list(): Promise<SearchProfile[]> {
      const rows = unwrapList(
        await request<Record<string, unknown>[] | Paginated<Record<string, unknown>>>("/search-profiles"),
      );
      return rows.map(fromBackendSearchProfile);
    },
    async get(id: ID): Promise<SearchProfile> {
      const row = await request<Record<string, unknown>>(`/search-profiles/${id}`);
      return fromBackendSearchProfile(row);
    },
    async remove(id: ID): Promise<void> {
      await request(`/search-profiles/${id}`, { method: "DELETE" });
    },
  },

  sourcing: {
    plan(payload: { search_profile_id?: ID; search_profile?: Partial<SearchProfile> } | Partial<SearchProfile>): Promise<SourcingPlan> {
      return (async () => {
        const profileId =
          (payload as { search_profile_id?: ID }).search_profile_id ??
          (payload as Partial<SearchProfile>).id;
        if (!profileId) {
          throw new ApiError("search_profile_id is required to preview a sourcing plan", 400);
        }
        const response = await request<{
          search_profile_id: ID;
          startup_id: ID;
          plan: SourcingPlan | Record<string, unknown>;
        }>("/sourcing/plan", {
          method: "POST",
          body: JSON.stringify({ search_profile_id: profileId }),
        });
        const plan = (response.plan ?? {}) as SourcingPlan;
        return {
          ...plan,
          search_profile_id: response.search_profile_id,
          queries: (plan.queries as SourcingPlan["queries"]) ?? ((plan as { search_queries?: string[] }).search_queries ?? []),
          sources: (plan.sources as SourcingPlan["sources"]) ?? ((plan as { sources_to_crawl?: string[] }).sources_to_crawl ?? []),
          excludes: (plan.excludes as string[]) ?? ((plan as { excluded_domains?: string[] }).excluded_domains ?? []),
          rules: (plan.rules as SourcingPlan["rules"]) ?? ((plan as { crawler_rules?: string[] }).crawler_rules ?? []),
        };
      })();
    },
    createJob(payload: { search_profile_id?: ID; plan?: SourcingPlan } | Partial<SourcingJob>): Promise<SourcingJob> {
      const searchProfileId =
        (payload as { search_profile_id?: ID }).search_profile_id ??
        (payload as Partial<SourcingJob>).search_profile_id;
      return (async () => {
        const raw = await request<Record<string, unknown>>("/sourcing/jobs", {
          method: "POST",
          body: JSON.stringify({ search_profile_id: searchProfileId }),
        });
        return fromBackendSourcingJob(raw);
      })();
    },
    async listJobs(params?: { status?: string; search_profile_id?: ID }): Promise<SourcingJob[]> {
      const status = params?.status === "running" ? undefined : params?.status;
      const rows = unwrapList(
        await request<Record<string, unknown>[] | Paginated<Record<string, unknown>>>(
          `/sourcing/jobs${queryString({ status, search_profile_id: params?.search_profile_id })}`,
        ),
      ).map(fromBackendSourcingJob);
      if (params?.status === "running") {
        return rows.filter((job) => ["running", "queued", "discovering", "crawling", "extracting", "verifying", "matching"].includes(job.status));
      }
      return rows;
    },
    async getJob(id: ID): Promise<SourcingJob> {
      return fromBackendSourcingJob(await request<Record<string, unknown>>(`/sourcing/jobs/${id}`));
    },
    async start(id: ID): Promise<SourcingJob> {
      return fromBackendSourcingJob(await request<Record<string, unknown>>(`/sourcing/jobs/${id}/start`, { method: "POST" }));
    },
    async pause(id: ID): Promise<SourcingJob> {
      return fromBackendSourcingJob(await request<Record<string, unknown>>(`/sourcing/jobs/${id}/pause`, { method: "POST" }));
    },
    async resume(id: ID): Promise<SourcingJob> {
      return fromBackendSourcingJob(await request<Record<string, unknown>>(`/sourcing/jobs/${id}/resume`, { method: "POST" }));
    },
    async cancel(id: ID): Promise<SourcingJob> {
      return fromBackendSourcingJob(await request<Record<string, unknown>>(`/sourcing/jobs/${id}/cancel`, { method: "POST" }));
    },
    async excludeDomain(id: ID, payload: { domain: string; reason?: string }): Promise<SourcingJob> {
      return fromBackendSourcingJob(
        await request<Record<string, unknown>>(`/sourcing/jobs/${id}/exclude-domain`, {
          method: "POST",
          body: JSON.stringify(payload),
        }),
      );
    },
    async skipDomain(id: ID, payload: { domain: string; reason?: string }): Promise<SourcingJob> {
      return fromBackendSourcingJob(
        await request<Record<string, unknown>>(`/sourcing/jobs/${id}/skip-domain`, {
          method: "POST",
          body: JSON.stringify(payload),
        }),
      );
    },
    async events(id: ID): Promise<SourcingEvent[]> {
      const rows = unwrapList(
        await request<Record<string, unknown>[] | Paginated<Record<string, unknown>>>(`/sourcing/jobs/${id}/events`),
      );
      return rows.map(fromBackendSourcingEvent);
    },
    async results(id: ID): Promise<SourcingResult[]> {
      const rows = unwrapList(
        await request<Record<string, unknown>[] | Paginated<Record<string, unknown>>>(`/sourcing/jobs/${id}/results`),
      );
      return rows.map(fromBackendSourcingResult);
    },
    async updateResult(id: ID, payload: Partial<SourcingResult>): Promise<SourcingResult> {
      const action = payload.status ?? (payload as { action?: string }).action;
      const raw = await request<Record<string, unknown>>(`/sourcing/results/${id}`, {
        method: "PATCH",
        body: JSON.stringify({ action }),
      });
      return fromBackendSourcingResult(raw);
    },
  },

  gmail: {
    async status(): Promise<GmailStatus> {
      const raw = await request<Record<string, unknown>>("/gmail/status");
      return {
        connected: Boolean(raw.connected),
        configured: raw.configured !== false,
        demo_mode: Boolean(raw.demo_mode),
        email: (raw.email as string | null) ?? null,
        expires_at: (raw.token_expiry as string | null) ?? (raw.expires_at as string | null) ?? null,
        token_expiry: (raw.token_expiry as string | null) ?? null,
        scopes: Array.isArray(raw.scopes) ? (raw.scopes as string[]) : [],
        message: (raw.message as string | null) ?? null,
        redirect_uri: (raw.redirect_uri as string | null) ?? null,
      };
    },
    async authorizeUrl(): Promise<GmailAuthorizeUrl> {
      const raw = await request<Record<string, unknown>>("/gmail/authorize-url");
      const url = String(raw.authorize_url ?? raw.authorization_url ?? "");
      if (!url) {
        throw new ApiError("Gmail authorization URL was empty", 503, raw);
      }
      return {
        authorize_url: url,
        authorization_url: url,
        state: raw.state as string | undefined,
        scopes: Array.isArray(raw.scopes) ? (raw.scopes as string[]) : [],
      };
    },
    async demoConnect(): Promise<GmailStatus> {
      const raw = await request<Record<string, unknown>>("/gmail/demo-connect", {
        method: "POST",
      });
      return {
        connected: Boolean(raw.connected),
        configured: raw.configured !== false,
        demo_mode: Boolean(raw.demo_mode),
        email: (raw.email as string | null) ?? null,
        expires_at: (raw.token_expiry as string | null) ?? (raw.expires_at as string | null) ?? null,
        token_expiry: (raw.token_expiry as string | null) ?? null,
        scopes: Array.isArray(raw.scopes) ? (raw.scopes as string[]) : [],
        message: (raw.message as string | null) ?? null,
        redirect_uri: (raw.redirect_uri as string | null) ?? null,
      };
    },
    async callback(payload: { code?: string; state?: string; [key: string]: unknown }): Promise<GmailStatus> {
      await request<Record<string, unknown>>("/gmail/callback", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      return this.status();
    },
    createDraft(payload: Partial<EmailDraft>): Promise<EmailDraft> {
      return request<EmailDraft>("/gmail/drafts", {
        method: "POST",
        body: JSON.stringify({
          to_email: payload.recipient_email ?? (payload as { to_email?: string }).to_email,
          subject: payload.subject,
          body: payload.body,
          pipeline_entry_id: payload.pipeline_entry_id ?? null,
          create_in_gmail: true,
        }),
      });
    },
    approveSend(id: ID, payload?: Partial<EmailDraft>): Promise<EmailDraft> {
      return (async () => {
        if (payload?.subject || payload?.body) {
          await request(`/gmail/drafts/${id}`, {
            method: "PATCH",
            body: JSON.stringify({
              subject: payload.subject,
              body: payload.body,
              to_email: payload.recipient_email,
            }),
          });
        }
        return request<EmailDraft>(`/gmail/drafts/${id}/approve-send`, {
          method: "POST",
        });
      })();
    },
  },

  smartReplies: {
    async list(): Promise<SmartReply[]> {
      return unwrapList(await request<SmartReply[] | Paginated<SmartReply>>("/smart-replies"));
    },
    create(payload: Partial<SmartReply>): Promise<SmartReply> {
      return request<SmartReply>("/smart-replies", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
    approveSend(id: ID, payload?: Partial<SmartReply>): Promise<SmartReply> {
      return request<SmartReply>(`/smart-replies/${id}/approve-send`, {
        method: "POST",
        body: JSON.stringify(payload ?? {}),
      });
    },
  },

  startup: {
    async getMine(): Promise<Startup | null> {
      const page = await request<Paginated<Startup> | Startup[]>("/startups?page_size=1");
      const items = unwrapList(page);
      const startup = items[0] ?? null;
      if (startup?.id) startupStorage.set(String(startup.id));
      return startup;
    },
    async save(payload: Partial<Startup>): Promise<Startup> {
      const currentId = payload.id ? String(payload.id) : startupStorage.get();
      const body = { ...payload };
      delete (body as { id?: unknown }).id;
      delete (body as { owner_id?: unknown }).owner_id;
      delete (body as { created_at?: unknown }).created_at;
      delete (body as { updated_at?: unknown }).updated_at;
      delete (body as { ai_summary?: unknown }).ai_summary;

      const saved = currentId
        ? await request<Startup>(`/startups/${currentId}`, {
            method: "PATCH",
            body: JSON.stringify(body),
          })
        : await request<Startup>("/startups", {
            method: "POST",
            body: JSON.stringify(body),
          });
      if (saved.id) startupStorage.set(String(saved.id));
      return saved;
    },
    async upload(kind: "pitch_deck" | "one_pager", file: File): Promise<Startup> {
      const startupId = await requireStartupId();
      const form = new FormData();
      form.set("kind", kind);
      form.set("file", file);
      return request<Startup>(`/startups/${startupId}/upload`, {
        method: "POST",
        body: form,
      });
    },
    async summarize(): Promise<Startup> {
      const startupId = await requireStartupId();
      await request(`/startups/${startupId}/summarize`, {
        method: "POST",
        body: JSON.stringify({ refresh_embedding: true }),
      });
      return request<Startup>(`/startups/${startupId}`);
    },
  },

  discovery: {
    async run(payload: { startup_id?: ID; sectors?: string[]; geographies?: string[]; limit?: number }): Promise<DiscoveryRun> {
      const startupId = payload.startup_id ? String(payload.startup_id) : await requireStartupId();
      const domains = await request<DiscoveredDomain[]>("/discovery/run", {
        method: "POST",
        body: JSON.stringify({
          startup_id: startupId,
          max_results_per_query: payload.limit ?? 10,
        }),
      });
      return {
        queries: [],
        domains,
      };
    },
    async list(params?: { status?: string; query?: string }): Promise<DiscoveredDomain[]> {
      return unwrapList(
        await request<DiscoveredDomain[] | Paginated<DiscoveredDomain>>(
          `/discovery/domains${queryString({ status: params?.status, page_size: 100 })}`,
        ),
      );
    },
  },

  investors: {
    async list(params?: {
      q?: string;
      type?: string;
      stage?: string;
      sector?: string;
      geography?: string;
      min_confidence?: number;
    }): Promise<Investor[]> {
      return unwrapList(
        await request<Investor[] | Paginated<Investor>>(
          `/investors${queryString({
            query: params?.q,
            stage: params?.stage,
            sector: params?.sector,
            geography: params?.geography,
            page_size: 50,
          })}`,
        ),
      );
    },
    get(idOrSlug: ID): Promise<Investor> {
      return request<Investor>(`/investors/${idOrSlug}`);
    },
  },

  matches: {
    async run(startup_id?: ID): Promise<{ job?: Job; matches?: InvestorMatch[] }> {
      const id = startup_id ? String(startup_id) : await requireStartupId();
      const result = await request<{ startup_id: ID; matches: InvestorMatch[] }>("/matches/refresh", {
        method: "POST",
        body: JSON.stringify({ startup_id: id, limit: 50, explain: true }),
      });
      return { matches: result.matches };
    },
    async list(startup_id?: ID): Promise<InvestorMatch[]> {
      const id = startup_id ? String(startup_id) : await requireStartupId();
      return unwrapList(await request<InvestorMatch[] | Paginated<InvestorMatch>>(`/matches/startups/${id}`));
    },
  },

  pipeline: {
    async list(): Promise<PipelineEntry[]> {
      const startupId = await requireStartupId();
      const board = await request<{ columns?: Record<string, PipelineEntry[]>; entries?: PipelineEntry[] }>(
        `/pipeline/startups/${startupId}/board`,
      );
      if (board.entries) return board.entries;
      if (board.columns) return Object.values(board.columns).flat();
      return unwrapList(board as unknown as PipelineEntry[]);
    },
    get(id: ID): Promise<PipelineEntry> {
      return request<PipelineEntry>(`/pipeline/${id}`);
    },
    create(payload: { investor_id: ID; startup_id?: ID; status?: PipelineStatus }): Promise<PipelineEntry> {
      return (async () => {
        const startupId = payload.startup_id ? String(payload.startup_id) : await requireStartupId();
        return request<PipelineEntry>("/pipeline", {
          method: "POST",
          body: JSON.stringify({
            investor_id: payload.investor_id,
            startup_id: startupId,
            status: payload.status ?? "prospect",
          }),
        });
      })();
    },
    update(id: ID, payload: Partial<PipelineEntry>): Promise<PipelineEntry> {
      return request<PipelineEntry>(`/pipeline/${id}`, {
        method: "PATCH",
        body: JSON.stringify(payload),
      });
    },
    move(id: ID, payload: { status: PipelineStatus; position: number }): Promise<PipelineEntry> {
      return request<PipelineEntry>(`/pipeline/${id}`, {
        method: "PATCH",
        body: JSON.stringify({ status: payload.status, position: payload.position }),
      });
    },
    addActivity(id: ID, payload: Partial<PipelineActivity>): Promise<PipelineActivity> {
      return request<PipelineActivity>(`/pipeline/${id}/activities`, {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
  },

  outreach: {
    generate(payload: {
      pipeline_entry_id: ID;
      outreach_type: OutreachType;
      context?: string;
      tone?: string;
    }): Promise<OutreachMessage> {
      return request<OutreachMessage>("/outreach/generate", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
    save(id: ID, payload: Partial<OutreachMessage>): Promise<OutreachMessage> {
      return request<OutreachMessage>(`/outreach/${id}`, {
        method: "PATCH",
        body: JSON.stringify(payload),
      });
    },
    async list(params?: { pipeline_entry_id?: ID; outreach_type?: OutreachType }): Promise<OutreachMessage[]> {
      if (!params?.pipeline_entry_id) return [];
      return unwrapList(
        await request<OutreachMessage[] | Paginated<OutreachMessage>>(
          `/outreach/pipeline/${params.pipeline_entry_id}`,
        ),
      );
    },
  },

  recommendations: {
    async list(params?: { category?: string; include_dismissed?: boolean }): Promise<Recommendation[]> {
      const startupId = await requireStartupId();
      return unwrapList(
        await request<Recommendation[] | Paginated<Recommendation>>(
          `/recommendations/startups/${startupId}${queryString({
            category: params?.category,
            include_dismissed: params?.include_dismissed,
          })}`,
        ),
      );
    },
    dismiss(id: ID): Promise<Recommendation> {
      return request<Recommendation>(`/recommendations/${id}/dismiss`, { method: "POST" });
    },
  },

  search: {
    async query(q: string, filters?: { type?: string; limit?: number }): Promise<SearchResult[]> {
      const raw = await request<Record<string, unknown> | SearchResult[]>(
        `/search${queryString({ q, entity_type: filters?.type, limit: filters?.limit ?? 20 })}`,
      );

      if (Array.isArray(raw)) return raw as SearchResult[];
      if (raw && typeof raw === "object") {
        const results = raw.results;
        if (Array.isArray(results) && results.length) return results as SearchResult[];
        const items = raw.items;
        if (Array.isArray(items) && items.length) return items as SearchResult[];
        const investors = Array.isArray(raw.investors) ? (raw.investors as Array<Record<string, unknown>>) : [];
        const startups = Array.isArray(raw.startups) ? (raw.startups as Array<Record<string, unknown>>) : [];
        const mapped = [
          ...investors.map((item) => mapInvestorSearchResult(item)),
          ...startups.map((item) => mapStartupSearchResult(item)),
        ];
        if (mapped.length) return mapped;
      }
      return unwrapList(raw as unknown as SearchResult[] | Paginated<SearchResult>);
    },
  },

  admin: {
    async stats(): Promise<AdminStats> {
      const raw = await request<Record<string, unknown>>("/admin/stats");
      return normalizeAdminStats(raw);
    },
    async health(): Promise<AdminStats["health"]> {
      const stats = await this.stats();
      return stats.health;
    },
    async jobs(params?: { status?: string; type?: JobType }): Promise<Job[]> {
      return unwrapList(
        await request<Job[] | Paginated<Job>>(
          `/admin/jobs${queryString({ status: params?.status, job_type: params?.type, page_size: 50 })}`,
        ),
      );
    },
    createJob(payload: { job_type: JobType; payload?: Record<string, unknown> }): Promise<Job> {
      return request<Job>("/admin/jobs", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
    async blacklist(): Promise<DomainBlacklistEntry[]> {
      const stats = await request<Record<string, unknown>>("/admin/stats");
      const list = (stats.blacklist ?? stats.domain_blacklist ?? []) as DomainBlacklistEntry[];
      return Array.isArray(list) ? list : [];
    },
    addBlacklist(payload: { domain: string; reason: string }): Promise<DomainBlacklistEntry> {
      return request<DomainBlacklistEntry>("/admin/blacklist", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
  },
};

function cleanSearchProfile(payload: Partial<SearchProfile>): Partial<SearchProfile> {
  const clean = { ...payload };
  delete clean.id;
  delete clean.created_at;
  delete clean.updated_at;
  return clean;
}

async function toBackendSearchProfile(
  payload: Partial<SearchProfile>,
  options?: { forUpdate?: boolean },
): Promise<Record<string, unknown>> {
  const clean = cleanSearchProfile(payload);
  const startupId = clean.startup_id ? String(clean.startup_id) : await requireStartupId();

  const leadOrFollow = clean.lead_or_follow_on ?? null;
  const body: Record<string, unknown> = {
    name: clean.name,
    investor_types: clean.investor_types ?? [],
    funding_stages: clean.stages ?? [],
    geographies: clean.geographies ?? [],
    sectors: clean.sectors ?? [],
    cheque_size_min: clean.check_size_min ?? null,
    cheque_size_max: clean.check_size_max ?? null,
    recent_activity_days: parseRecentActivityDays(clean.recent_activity),
    accept_cold_applications: clean.accepts_cold_applications ?? null,
    lead_investor: leadOrFollow === "lead" || leadOrFollow === "both" ? true : leadOrFollow === "follow_on" ? false : null,
    follow_on_investor: leadOrFollow === "follow_on" || leadOrFollow === "both" ? true : leadOrFollow === "lead" ? false : null,
    portfolio_similarity: clean.description ?? null,
    preferred_thesis: clean.thesis ?? null,
    keywords: clean.keywords ?? [],
    exclude_keywords: clean.exclude_keywords ?? [],
    exclude_domains: clean.exclude_domains ?? [],
    max_crawl_depth: clean.max_depth ?? 2,
    max_domains: clean.max_domains ?? 50,
    is_active: clean.status ? clean.status !== "archived" : true,
  };

  if (!options?.forUpdate) {
    body.startup_id = startupId;
  }

  // Drop undefined keys
  Object.keys(body).forEach((key) => {
    if (body[key] === undefined) delete body[key];
  });
  return body;
}

function fromBackendSearchProfile(raw: Record<string, unknown>): SearchProfile {
  const lead = Boolean(raw.lead_investor);
  const follow = Boolean(raw.follow_on_investor);
  let lead_or_follow_on: SearchProfile["lead_or_follow_on"] = null;
  if (lead && follow) lead_or_follow_on = "both";
  else if (lead) lead_or_follow_on = "lead";
  else if (follow) lead_or_follow_on = "follow_on";

  return {
    id: String(raw.id),
    startup_id: raw.startup_id ? String(raw.startup_id) : null,
    name: String(raw.name ?? ""),
    description: (raw.portfolio_similarity as string | null) ?? null,
    status: raw.is_active === false ? "archived" : "active",
    investor_types: (raw.investor_types as SearchProfile["investor_types"]) ?? [],
    stages: (raw.funding_stages as SearchProfile["stages"]) ?? ((raw.stages as SearchProfile["stages"]) ?? []),
    geographies: (raw.geographies as string[]) ?? [],
    sectors: (raw.sectors as string[]) ?? [],
    check_size_min: (raw.cheque_size_min as number | null) ?? null,
    check_size_max: (raw.cheque_size_max as number | null) ?? null,
    currency: "USD",
    recent_activity: raw.recent_activity_days ? `${raw.recent_activity_days} days` : "",
    accepts_cold_applications: (raw.accept_cold_applications as boolean | null) ?? null,
    lead_or_follow_on,
    thesis: (raw.preferred_thesis as string | null) ?? null,
    keywords: (raw.keywords as string[]) ?? [],
    exclude_keywords: (raw.exclude_keywords as string[]) ?? [],
    exclude_domains: (raw.exclude_domains as string[]) ?? [],
    max_depth: (raw.max_crawl_depth as number | null) ?? 2,
    max_domains: (raw.max_domains as number | null) ?? 50,
    created_at: raw.created_at as string | undefined,
    updated_at: raw.updated_at as string | undefined,
  };
}

const RUNNING_BACKEND_STATUSES = new Set([
  "queued",
  "discovering",
  "crawling",
  "extracting",
  "verifying",
  "matching",
]);

function mapSourcingJobStatus(status: unknown): SourcingJob["status"] {
  const value = String(status ?? "draft");
  if (value === "draft" || value === "waiting_approval") return "planned";
  if (RUNNING_BACKEND_STATUSES.has(value)) return "running";
  if (value === "paused") return "paused";
  if (value === "completed") return "completed";
  if (value === "failed") return "failed";
  if (value === "cancelled") return "cancelled";
  return value as SourcingJob["status"];
}

function fromBackendSourcingJob(raw: Record<string, unknown>): SourcingJob {
  const domainsFound = Number(raw.domains_found ?? 0);
  const domainsCrawled = Number(raw.domains_crawled ?? 0);
  const percent =
    typeof raw.progress === "number"
      ? raw.progress
      : domainsFound > 0
        ? Math.round((domainsCrawled / domainsFound) * 100)
        : 0;
  const plan = (raw.plan && typeof raw.plan === "object" ? raw.plan : null) as Record<string, unknown> | null;
  const planProfile = (plan?.search_profile && typeof plan.search_profile === "object"
    ? plan.search_profile
    : null) as Record<string, unknown> | null;
  const searchProfileRaw = raw.search_profile;
  const searchProfile =
    searchProfileRaw && typeof searchProfileRaw === "object"
      ? fromBackendSearchProfile(searchProfileRaw as Record<string, unknown>)
      : planProfile
        ? {
            id: String(planProfile.id ?? raw.search_profile_id ?? ""),
            name: String(planProfile.name ?? "Sourcing job"),
            investor_types: [],
            stages: [],
            geographies: [],
            sectors: [],
            keywords: [],
            exclude_keywords: [],
            exclude_domains: [],
          }
        : null;

  return {
    id: String(raw.id),
    search_profile_id: raw.search_profile_id ? String(raw.search_profile_id) : null,
    search_profile: searchProfile,
    status: mapSourcingJobStatus(raw.status),
    phase: (raw.current_phase as string | null) ?? (raw.phase as string | null) ?? null,
    plan: (raw.plan as SourcingPlan | null) ?? null,
    progress: percent,
    current_domain: (raw.current_website as string | null) ?? (raw.current_domain as string | null) ?? null,
    current_url: (raw.current_website as string | null)
      ? `https://${String(raw.current_website)}`
      : ((raw.current_url as string | null) ?? null),
    counters: {
      domains_total: domainsFound,
      domains_processed: domainsCrawled,
      pages_crawled: domainsCrawled,
      results_found: Number(raw.profiles_created ?? 0),
      results_verified: Number(raw.profiles_verified ?? 0),
      matches_created: Number(raw.matches_created ?? 0),
    },
    started_at: (raw.started_at as string | null) ?? null,
    completed_at: (raw.completed_at as string | null) ?? null,
    error_message: (raw.error_message as string | null) ?? null,
    created_at: raw.created_at as string | undefined,
    updated_at: raw.updated_at as string | undefined,
  };
}

function fromBackendSourcingEvent(raw: Record<string, unknown>): SourcingEvent {
  const details = (raw.details && typeof raw.details === "object" ? raw.details : {}) as Record<string, unknown>;
  return {
    id: String(raw.id),
    job_id: String(raw.job_id),
    event_type: String(raw.phase ?? raw.event_type ?? "update"),
    phase: (raw.phase as string | null) ?? null,
    domain: (details.domain as string | null) ?? (raw.domain as string | null) ?? null,
    url: (details.url as string | null) ?? (raw.url as string | null) ?? null,
    title: (raw.title as string | null) ?? null,
    message: (raw.message as string | null) ?? null,
    data: details,
    created_at: raw.created_at as string | undefined,
    updated_at: raw.updated_at as string | undefined,
  };
}

function evidenceLines(evidence: unknown): string[] {
  if (Array.isArray(evidence)) {
    return evidence.map((item) => String(item)).filter(Boolean);
  }
  if (!evidence || typeof evidence !== "object") return [];
  const obj = evidence as Record<string, unknown>;
  const lines: string[] = [];
  const breakdown = obj.score_breakdown;
  if (breakdown && typeof breakdown === "object") {
    const total = (breakdown as Record<string, unknown>).total;
    if (total != null) lines.push(`Match score ${total}`);
    for (const [key, value] of Object.entries(breakdown as Record<string, unknown>)) {
      if (key === "total" || key === "weights" || key === "evidence" || value == null) continue;
      if (typeof value === "number") lines.push(`${key}: ${value}`);
    }
  }
  if (obj.confidence != null) lines.push(`Confidence ${obj.confidence}`);
  if (obj.timestamp) lines.push(`Captured ${String(obj.timestamp)}`);
  if (Array.isArray(obj.source_urls)) {
    for (const url of obj.source_urls.slice(0, 3)) lines.push(String(url));
  }
  return lines;
}

function mapResultAction(action: unknown): SourcingResult["status"] {
  const value = String(action ?? "none");
  if (value === "viewed" || value === "shortlisted" || value === "excluded") return value;
  if (value === "none") return "new";
  return "new";
}

function fromBackendSourcingResult(raw: Record<string, unknown>): SourcingResult {
  const investor = (raw.investor && typeof raw.investor === "object" ? raw.investor : null) as Record<string, unknown> | null;
  const sourceUrls = Array.isArray(raw.source_urls)
    ? (raw.source_urls as string[])
    : Array.isArray(raw.sources)
      ? (raw.sources as string[])
      : [];
  return {
    id: String(raw.id),
    job_id: raw.job_id ? String(raw.job_id) : null,
    investor_id: raw.investor_id ? String(raw.investor_id) : null,
    investor: investor as SourcingResult["investor"],
    name: String(
      raw.name
        ?? investor?.name
        ?? raw.investor_name
        ?? "Unknown investor",
    ),
    domain: (raw.domain as string | null) ?? (investor?.domain as string | null) ?? null,
    website:
      (raw.website as string | null)
      ?? (investor?.website as string | null)
      ?? (sourceUrls[0] ?? null),
    score: (raw.match_score as number | null) ?? (raw.score as number | null) ?? null,
    confidence: (raw.confidence as number | null) ?? null,
    verification: (raw.verification_status as string | null) ?? (raw.verification as string | null) ?? null,
    reason: (raw.reason as string | null) ?? null,
    evidence: evidenceLines(raw.evidence),
    sources: sourceUrls,
    status: mapResultAction(raw.action ?? raw.status),
    notes: (raw.notes as string | null) ?? null,
    metadata: {
      strengths: Array.isArray(raw.strengths) ? raw.strengths : [],
      weaknesses: Array.isArray(raw.weaknesses) ? raw.weaknesses : [],
      missing_information: Array.isArray(raw.missing_information) ? raw.missing_information : [],
    },
    created_at: raw.created_at as string | undefined,
    updated_at: raw.updated_at as string | undefined,
  };
}

function parseRecentActivityDays(value?: string | null): number | null {
  if (!value) return null;
  const match = String(value).match(/(\d+)/);
  return match ? Number(match[1]) : null;
}

function normalizeDashboard(raw: Record<string, unknown>): DashboardStats {
  const pipeline = (raw.pipeline_counts ?? raw.pipeline ?? {}) as DashboardStats["pipeline_counts"];
  return {
    pipeline_counts: {
      prospect: Number(pipeline.prospect ?? 0),
      research: Number(pipeline.research ?? 0),
      contacted: Number(pipeline.contacted ?? 0),
      meeting_scheduled: Number(pipeline.meeting_scheduled ?? 0),
      due_diligence: Number(pipeline.due_diligence ?? 0),
      rejected: Number(pipeline.rejected ?? 0),
      invested: Number(pipeline.invested ?? 0),
    },
    investor_type_distribution: (raw.investor_type_distribution ?? raw.investor_types ?? []) as DashboardStats["investor_type_distribution"],
    stage_distribution: (raw.stage_distribution ?? raw.stages ?? []) as DashboardStats["stage_distribution"],
    match_score_distribution: (raw.match_score_distribution ?? []) as DashboardStats["match_score_distribution"],
    monthly_activity: (raw.monthly_activity ?? raw.activity_timeline ?? []) as DashboardStats["monthly_activity"],
    recent_activity: (raw.recent_activity ?? []) as DashboardStats["recent_activity"],
    totals: {
      investors: Number((raw.totals as { investors?: number } | undefined)?.investors ?? raw.investors ?? 0),
      matches: Number((raw.totals as { matches?: number } | undefined)?.matches ?? raw.matches ?? 0),
      pipeline: Number((raw.totals as { pipeline?: number } | undefined)?.pipeline ?? raw.pipeline_total ?? 0),
      recommendations: Number((raw.totals as { recommendations?: number } | undefined)?.recommendations ?? 0),
    },
  };
}

function normalizeAdminStats(raw: Record<string, unknown>): AdminStats {
  const jobs = (raw.jobs ?? raw.job_counts ?? {}) as Record<string, number>;
  const healthRaw = (raw.health ?? raw.database_health ?? {}) as Record<string, unknown>;
  return {
    investors: Number(raw.investors ?? raw.investor_count ?? 0),
    crawled_pages: Number(raw.crawled_pages ?? (raw.crawler as { total_crawls?: number } | undefined)?.total_crawls ?? 0),
    pending_jobs: Number(raw.pending_jobs ?? jobs.pending ?? 0),
    failed_jobs: Number(raw.failed_jobs ?? jobs.failed ?? 0),
    blacklisted_domains: Number(raw.blacklisted_domains ?? 0),
    health: {
      api: (healthRaw.api as AdminStats["health"]["api"]) ?? "ok",
      database: (healthRaw.database as AdminStats["health"]["database"]) ?? "ok",
      worker: (healthRaw.worker as AdminStats["health"]["worker"]) ?? "ok",
      crawler: (healthRaw.crawler as AdminStats["health"]["crawler"]) ?? "ok",
    },
  };
}
