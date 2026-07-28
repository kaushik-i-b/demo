import type {
  AdminStats,
  AuthTokens,
  DashboardStats,
  DiscoveredDomain,
  DiscoveryRun,
  DomainBlacklistEntry,
  ID,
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
  SearchResult,
  Startup,
  User,
} from "../types";

const API_URL = import.meta.env.VITE_API_URL ?? "http://localhost:8000/api/v1";
const TOKEN_KEY = "fundraise_ai_access_token";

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

function getToken(): string | null {
  return window.localStorage.getItem(TOKEN_KEY);
}

async function parseResponse<T>(response: Response): Promise<T> {
  const isJson = response.headers.get("content-type")?.includes("application/json");
  const payload = isJson ? await response.json().catch(() => null) : await response.text();

  if (!response.ok) {
    const message =
      typeof payload === "object" && payload && "detail" in payload
        ? String((payload as { detail: unknown }).detail)
        : response.statusText || "Request failed";
    throw new ApiError(message, response.status, payload);
  }

  return payload as T;
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = getToken();
  const headers = new Headers(options.headers);
  const isFormData = options.body instanceof FormData;

  if (!headers.has("Content-Type") && !isFormData) {
    headers.set("Content-Type", "application/json");
  }
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  const response = await fetch(`${API_URL}${path}`, {
    ...options,
    headers,
  });

  return parseResponse<T>(response);
}

function unwrapList<T>(payload: T[] | Paginated<T> | { results?: T[]; data?: T[] }): T[] {
  if (Array.isArray(payload)) return payload;
  if ("items" in payload && Array.isArray(payload.items)) return payload.items;
  if ("results" in payload && Array.isArray(payload.results)) return payload.results;
  if ("data" in payload && Array.isArray(payload.data)) return payload.data;
  return [];
}

export const tokenStorage = {
  key: TOKEN_KEY,
  get: getToken,
  set(token: string) {
    window.localStorage.setItem(TOKEN_KEY, token);
  },
  clear() {
    window.localStorage.removeItem(TOKEN_KEY);
  },
};

export const api = {
  auth: {
    async login(email: string, password: string): Promise<AuthTokens> {
      const form = new URLSearchParams();
      form.set("username", email);
      form.set("password", password);
      return request<AuthTokens>("/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: form,
      });
    },
    register(payload: { email: string; password: string; full_name: string }): Promise<AuthTokens | User> {
      return request<AuthTokens | User>("/auth/register", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
    me(): Promise<User> {
      return request<User>("/auth/me");
    },
  },

  dashboard: {
    get(): Promise<DashboardStats> {
      return request<DashboardStats>("/dashboard");
    },
  },

  startup: {
    async getMine(): Promise<Startup | null> {
      const startups = await request<Startup[] | Paginated<Startup> | Startup>("/startups/me");
      if (Array.isArray(startups)) return startups[0] ?? null;
      if ("items" in startups) return startups.items[0] ?? null;
      return startups;
    },
    save(payload: Partial<Startup>): Promise<Startup> {
      return request<Startup>("/startups/me", {
        method: "PUT",
        body: JSON.stringify(payload),
      });
    },
    upload(kind: "pitch_deck" | "one_pager", file: File): Promise<Startup> {
      const form = new FormData();
      form.set("kind", kind);
      form.set("file", file);
      return request<Startup>("/startups/me/uploads", {
        method: "POST",
        body: form,
      });
    },
    summarize(): Promise<Startup> {
      return request<Startup>("/startups/me/summarize", { method: "POST" });
    },
  },

  discovery: {
    run(payload: { startup_id?: ID; sectors?: string[]; geographies?: string[]; limit?: number }): Promise<DiscoveryRun> {
      return request<DiscoveryRun>("/discovery/run", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
    async list(params?: { status?: string; query?: string }): Promise<DiscoveredDomain[]> {
      return unwrapList(await request<DiscoveredDomain[] | Paginated<DiscoveredDomain>>(`/discovery/domains${queryString(params)}`));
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
      return unwrapList(await request<Investor[] | Paginated<Investor>>(`/investors${queryString(params)}`));
    },
    get(idOrSlug: ID): Promise<Investor> {
      return request<Investor>(`/investors/${idOrSlug}`);
    },
  },

  matches: {
    run(startup_id?: ID): Promise<{ job?: Job; matches?: InvestorMatch[] }> {
      return request<{ job?: Job; matches?: InvestorMatch[] }>("/matches/run", {
        method: "POST",
        body: JSON.stringify({ startup_id }),
      });
    },
    async list(startup_id?: ID): Promise<InvestorMatch[]> {
      return unwrapList(await request<InvestorMatch[] | Paginated<InvestorMatch>>(`/matches${queryString({ startup_id })}`));
    },
  },

  pipeline: {
    async list(): Promise<PipelineEntry[]> {
      return unwrapList(await request<PipelineEntry[] | Paginated<PipelineEntry>>("/pipeline"));
    },
    get(id: ID): Promise<PipelineEntry> {
      return request<PipelineEntry>(`/pipeline/${id}`);
    },
    create(payload: { investor_id: ID; startup_id?: ID; status?: PipelineStatus }): Promise<PipelineEntry> {
      return request<PipelineEntry>("/pipeline", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
    update(id: ID, payload: Partial<PipelineEntry>): Promise<PipelineEntry> {
      return request<PipelineEntry>(`/pipeline/${id}`, {
        method: "PATCH",
        body: JSON.stringify(payload),
      });
    },
    move(id: ID, payload: { status: PipelineStatus; position: number }): Promise<PipelineEntry> {
      return request<PipelineEntry>(`/pipeline/${id}/move`, {
        method: "POST",
        body: JSON.stringify(payload),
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
      return unwrapList(await request<OutreachMessage[] | Paginated<OutreachMessage>>(`/outreach${queryString(params)}`));
    },
  },

  recommendations: {
    async list(params?: { category?: string; include_dismissed?: boolean }): Promise<Recommendation[]> {
      return unwrapList(await request<Recommendation[] | Paginated<Recommendation>>(`/recommendations${queryString(params)}`));
    },
    dismiss(id: ID): Promise<Recommendation> {
      return request<Recommendation>(`/recommendations/${id}/dismiss`, { method: "POST" });
    },
  },

  search: {
    async query(q: string, filters?: { type?: string; limit?: number }): Promise<SearchResult[]> {
      return unwrapList(await request<SearchResult[] | Paginated<SearchResult>>(`/search${queryString({ q, ...filters })}`));
    },
  },

  admin: {
    stats(): Promise<AdminStats> {
      return request<AdminStats>("/admin/stats");
    },
    health(): Promise<AdminStats["health"]> {
      return request<AdminStats["health"]>("/admin/health");
    },
    async jobs(params?: { status?: string; type?: JobType }): Promise<Job[]> {
      return unwrapList(await request<Job[] | Paginated<Job>>(`/admin/jobs${queryString(params)}`));
    },
    createJob(payload: { job_type: JobType; payload?: Record<string, unknown> }): Promise<Job> {
      return request<Job>("/admin/jobs", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
    async blacklist(): Promise<DomainBlacklistEntry[]> {
      return unwrapList(await request<DomainBlacklistEntry[] | Paginated<DomainBlacklistEntry>>("/admin/blacklist"));
    },
    addBlacklist(payload: { domain: string; reason: string }): Promise<DomainBlacklistEntry> {
      return request<DomainBlacklistEntry>("/admin/blacklist", {
        method: "POST",
        body: JSON.stringify(payload),
      });
    },
  },
};
