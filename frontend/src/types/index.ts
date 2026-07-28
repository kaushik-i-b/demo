export type ID = string;

export type UserRole = "founder" | "admin" | "viewer";
export type StartupStage =
  | "idea"
  | "pre_seed"
  | "seed"
  | "series_a"
  | "series_b"
  | "series_c"
  | "growth"
  | "other";
export type InvestorType =
  | "vc"
  | "angel"
  | "angel_group"
  | "accelerator"
  | "incubator"
  | "family_office"
  | "corporate"
  | "unknown";
export type PipelineStatus =
  | "prospect"
  | "research"
  | "contacted"
  | "meeting_scheduled"
  | "due_diligence"
  | "rejected"
  | "invested";
export type JobStatus = "pending" | "running" | "completed" | "failed" | "cancelled";
export type JobType =
  | "discover"
  | "crawl"
  | "recrawl"
  | "embed"
  | "match"
  | "news_refresh"
  | "thesis_update"
  | "portfolio_detect";
export type OutreachType = "cold_email" | "warm_intro" | "linkedin" | "follow_up" | "thank_you";
export type ActivityType =
  | "note"
  | "email"
  | "meeting"
  | "task"
  | "status_change"
  | "attachment"
  | "system";

export interface Timestamped {
  id: ID;
  created_at?: string;
  updated_at?: string;
}

export interface User extends Timestamped {
  email: string;
  full_name: string;
  role: UserRole;
  is_active: boolean;
  last_login_at?: string | null;
}

export interface AuthTokens {
  access_token: string;
  refresh_token?: string;
  token_type?: string;
  user?: User;
}

export interface AuthResponse {
  user: User;
  tokens: {
    access_token: string;
    refresh_token: string;
    token_type?: string;
  };
}

export interface Startup extends Timestamped {
  owner_id?: ID;
  name: string;
  founder: string;
  website?: string | null;
  product_description: string;
  stage: StartupStage;
  geography: string;
  sectors: string[];
  funding_amount?: number | null;
  funding_currency: string;
  business_model?: string | null;
  traction?: string | null;
  team?: string | null;
  competitors?: string | null;
  pitch_deck_path?: string | null;
  one_pager_path?: string | null;
  ai_summary?: AISummary | null;
}

export interface AISummary {
  one_liner?: string;
  market?: string;
  traction?: string;
  differentiators?: string[];
  risks?: string[];
  fundraising_readiness?: number;
  [key: string]: unknown;
}

export interface Partner extends Timestamped {
  investor_id: ID;
  name: string;
  title?: string | null;
  bio?: string | null;
  email?: string | null;
  linkedin_url?: string | null;
  focus_areas: string[];
  source_url?: string | null;
  confidence_score: number;
}

export interface Fund extends Timestamped {
  investor_id: ID;
  name: string;
  size?: number | null;
  currency: string;
  vintage_year?: number | null;
  focus?: string | null;
  source_url?: string | null;
  confidence_score: number;
}

export interface PortfolioCompany extends Timestamped {
  investor_id: ID;
  name: string;
  website?: string | null;
  sector?: string | null;
  stage_at_investment?: string | null;
  description?: string | null;
  investment_date?: string | null;
  source_url?: string | null;
  confidence_score: number;
}

export interface Investor extends Timestamped {
  name: string;
  slug: string;
  investor_type: InvestorType;
  website?: string | null;
  domain?: string | null;
  description?: string | null;
  investment_thesis?: string | null;
  stages: string[];
  sectors: string[];
  geographies: string[];
  check_size_min?: number | null;
  check_size_max?: number | null;
  application_process?: string | null;
  public_email?: string | null;
  social_links: Record<string, string>;
  blog_url?: string | null;
  news_urls: string[];
  source_urls: string[];
  confidence_score: number;
  last_crawled_at?: string | null;
  is_blacklisted: boolean;
  partners?: Partner[];
  funds?: Fund[];
  portfolio_companies?: PortfolioCompany[];
}

export interface DiscoveredDomain extends Timestamped {
  domain: string;
  url: string;
  title?: string | null;
  snippet?: string | null;
  query_used: string;
  startup_id?: ID | null;
  investor_id?: ID | null;
  status: string;
  source: string;
}

export interface DiscoveryRun {
  queries: string[];
  domains: DiscoveredDomain[];
  job?: Job;
}

export interface InvestorMatch extends Timestamped {
  startup_id: ID;
  investor_id: ID;
  investor?: Investor;
  score: number;
  score_breakdown: Record<string, number>;
  reasoning?: string | null;
  strengths: string[];
  weaknesses: string[];
  recommendations: string[];
}

export interface PipelineEntry extends Timestamped {
  startup_id: ID;
  investor_id: ID;
  investor?: Investor;
  status: PipelineStatus;
  position: number;
  priority: number;
  next_follow_up_at?: string | null;
  activities?: PipelineActivity[];
  status_history?: StatusHistory[];
  outreach_messages?: OutreachMessage[];
}

export interface PipelineActivity extends Timestamped {
  pipeline_entry_id: ID;
  user_id?: ID | null;
  activity_type: ActivityType;
  title: string;
  body?: string | null;
  metadata?: Record<string, unknown>;
  attachment_path?: string | null;
  due_at?: string | null;
  completed_at?: string | null;
}

export interface StatusHistory extends Timestamped {
  pipeline_entry_id: ID;
  from_status?: string | null;
  to_status: string;
  changed_by?: ID | null;
  note?: string | null;
}

export interface OutreachMessage extends Timestamped {
  pipeline_entry_id: ID;
  user_id?: ID;
  outreach_type: OutreachType;
  subject?: string | null;
  body: string;
  edited_body?: string | null;
  citations: string[];
  is_sent: boolean;
  sent_at?: string | null;
}

export interface Recommendation extends Timestamped {
  startup_id: ID;
  category: string;
  title: string;
  explanation: string;
  priority: number;
  related_investor_id?: ID | null;
  related_investor?: Investor;
  metadata?: Record<string, unknown>;
  is_dismissed: boolean;
}

export interface Job extends Timestamped {
  job_type: JobType;
  status: JobStatus;
  payload: Record<string, unknown>;
  result: Record<string, unknown>;
  error_message?: string | null;
  attempts: number;
  max_attempts: number;
  scheduled_at?: string | null;
  started_at?: string | null;
  completed_at?: string | null;
  created_by?: ID | null;
}

export interface DomainBlacklistEntry extends Timestamped {
  domain: string;
  reason: string;
  created_by?: ID | null;
}

export interface CrawlRecord extends Timestamped {
  investor_id?: ID | null;
  domain: string;
  url: string;
  page_type: string;
  status_code?: number | null;
  success: boolean;
  extracted_data: Record<string, unknown>;
  confidence_score: number;
  error_message?: string | null;
  crawled_at: string;
}

export interface DashboardStats {
  pipeline_counts: Record<PipelineStatus, number>;
  investor_type_distribution: Array<{ name: string; value: number }>;
  stage_distribution: Array<{ name: string; value: number }>;
  match_score_distribution: Array<{ bucket: string; count: number }>;
  monthly_activity: Array<{ month: string; outreach: number; meetings: number; matches: number }>;
  recent_activity: Array<{ id: ID; title: string; body?: string; type: ActivityType | "job"; created_at: string }>;
  totals: {
    investors: number;
    matches: number;
    pipeline: number;
    recommendations: number;
  };
}

export interface SearchResult {
  id: ID;
  type: "investor" | "partner" | "portfolio" | "recommendation" | "activity" | "startup";
  title: string;
  subtitle?: string;
  snippet?: string;
  score?: number;
  url?: string;
}

export interface AdminStats {
  investors: number;
  crawled_pages: number;
  pending_jobs: number;
  failed_jobs: number;
  blacklisted_domains: number;
  health: {
    api: "ok" | "degraded" | "down";
    database?: "ok" | "degraded" | "down";
    worker?: "ok" | "degraded" | "down";
    crawler?: "ok" | "degraded" | "down";
  };
}

export interface Paginated<T> {
  items: T[];
  total?: number;
  page?: number;
  size?: number;
}

export type WorkspaceStatusKind =
  | "no_startup"
  | "needs_search"
  | "needs_plan_review"
  | "sourcing_running"
  | "sourcing_completed"
  | "active";

export type SearchProfileStatus = "draft" | "active" | "archived";
export type SourcingJobStatus = "planned" | "pending" | "running" | "paused" | "completed" | "failed" | "cancelled";
export type SourcingJobPhase =
  | "planning"
  | "querying"
  | "discovering"
  | "crawling"
  | "extracting"
  | "verifying"
  | "scoring"
  | "completed";
export type SourcingResultStatus = "new" | "viewed" | "shortlisted" | "excluded" | "dismissed";
export type SourcingEventType =
  | "job_created"
  | "job_started"
  | "job_paused"
  | "job_resumed"
  | "job_cancelled"
  | "phase_changed"
  | "domain_started"
  | "domain_skipped"
  | "domain_excluded"
  | "result_found"
  | "job_completed"
  | "job_failed"
  | "log";
export type EmailDraftStatus = "draft" | "approved" | "sent" | "failed";
export type SmartReplyStatus = "pending" | "edited" | "approved" | "sent" | "dismissed" | "failed";
export type SmartReplyClassification = "interested" | "not_now" | "not_fit" | "intro" | "question" | "meeting" | "other";

export interface WorkspaceStatus {
  status: WorkspaceStatusKind | (string & {});
  startup_id?: ID | null;
  search_profile_id?: ID | null;
  search_profiles_count?: number;
  active_job_id?: ID | null;
  plan_job_id?: ID | null;
  latest_job_id?: ID | null;
  completed_jobs_count?: number;
  running_jobs_count?: number;
  investors_ready?: number;
  replies_waiting?: number;
  follow_ups_due?: number;
  recent_discoveries_count?: number;
  totals?: Partial<DashboardStats["totals"]> & {
    sourcing_jobs?: number;
    sourcing_results?: number;
    investors_ready?: number;
    replies_waiting?: number;
    follow_ups_due?: number;
  };
  next_action?: string | null;
  message?: string | null;
  current_job?: SourcingJob | null;
  strongest_matches?: SourcingResult[];
  recent_discoveries?: SourcingResult[];
  running_jobs?: SourcingJob[];
  [key: string]: unknown;
}

export interface SearchProfile extends Timestamped {
  startup_id?: ID | null;
  name: string;
  description?: string | null;
  status?: SearchProfileStatus;
  investor_types: InvestorType[];
  stages: StartupStage[];
  geographies: string[];
  sectors: string[];
  check_size_min?: number | null;
  check_size_max?: number | null;
  currency?: string | null;
  recent_activity?: string | null;
  accepts_cold_applications?: boolean | null;
  lead_or_follow_on?: "lead" | "follow_on" | "both" | null;
  thesis?: string | null;
  keywords: string[];
  exclude_keywords: string[];
  exclude_domains: string[];
  max_depth?: number | null;
  max_domains?: number | null;
  metadata?: Record<string, unknown>;
}

export interface SourcingPlanQuery {
  query: string;
  source?: string;
  purpose?: string;
  weight?: number;
}

export interface SourcingPlanSource {
  name: string;
  url?: string;
  type?: string;
  enabled?: boolean;
}

export interface SourcingPlanEstimate {
  label?: string;
  domains?: number;
  pages?: number;
  minutes?: number;
  results?: number;
  [key: string]: unknown;
}

export interface SourcingPlanRule {
  label?: string;
  description?: string;
  type?: string;
  value?: unknown;
}

export interface SourcingPlan {
  id?: ID;
  job_id?: ID;
  search_profile_id?: ID;
  search_profile?: SearchProfile;
  queries: Array<string | SourcingPlanQuery>;
  estimates?: SourcingPlanEstimate[] | Record<string, unknown>;
  sources: Array<string | SourcingPlanSource>;
  excludes: string[];
  rules: Array<string | SourcingPlanRule>;
  summary?: string | null;
  created_at?: string;
  [key: string]: unknown;
}

export interface SourcingJob extends Timestamped {
  search_profile_id?: ID | null;
  search_profile?: SearchProfile | null;
  status: SourcingJobStatus;
  phase?: SourcingJobPhase | string | null;
  plan?: SourcingPlan | null;
  progress?: number | null;
  current_domain?: string | null;
  current_url?: string | null;
  counters?: {
    domains_total?: number;
    domains_processed?: number;
    pages_crawled?: number;
    results_found?: number;
    results_verified?: number;
    excluded_domains?: number;
    skipped_domains?: number;
    errors?: number;
    [key: string]: number | undefined;
  };
  started_at?: string | null;
  completed_at?: string | null;
  error_message?: string | null;
}

export interface SourcingEvent extends Timestamped {
  job_id: ID;
  event_type: SourcingEventType | (string & {});
  phase?: SourcingJobPhase | string | null;
  domain?: string | null;
  url?: string | null;
  title?: string | null;
  message?: string | null;
  data?: Record<string, unknown>;
}

export interface SourcingResult extends Timestamped {
  job_id?: ID | null;
  investor_id?: ID | null;
  investor?: Investor | null;
  name: string;
  domain?: string | null;
  website?: string | null;
  score?: number | null;
  confidence?: number | null;
  verification?: string | null;
  reason?: string | null;
  evidence: string[];
  sources: string[];
  status?: SourcingResultStatus;
  notes?: string | null;
  metadata?: Record<string, unknown>;
}

export interface GmailStatus {
  connected: boolean;
  configured?: boolean;
  demo_mode?: boolean;
  email?: string | null;
  expires_at?: string | null;
  token_expiry?: string | null;
  scopes?: string[];
  message?: string | null;
  redirect_uri?: string | null;
}

export interface GmailAuthorizeUrl {
  authorize_url: string;
  authorization_url?: string;
  state?: string;
  scopes?: string[];
}

export interface EmailDraft extends Timestamped {
  pipeline_entry_id?: ID | null;
  investor_id?: ID | null;
  recipient_email?: string | null;
  recipient_name?: string | null;
  subject: string;
  body: string;
  status?: EmailDraftStatus;
  citations?: string[];
  gmail_draft_id?: string | null;
  sent_at?: string | null;
  metadata?: Record<string, unknown>;
}

export interface SmartReply extends Timestamped {
  thread_id?: string | null;
  message_id?: string | null;
  from_email?: string | null;
  from_name?: string | null;
  subject?: string | null;
  inbound_body?: string | null;
  classification: SmartReplyClassification | (string & {});
  suggested_subject?: string | null;
  suggested_body: string;
  edited_body?: string | null;
  status?: SmartReplyStatus;
  confidence?: number | null;
  sent_at?: string | null;
  metadata?: Record<string, unknown>;
}
