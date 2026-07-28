import { useCallback, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { ArrowLeft, ExternalLink, Globe2, Mail, UsersRound } from "lucide-react";
import { api } from "../lib/api";
import { formatCurrency, formatDate, scorePercent, titleize } from "../lib/utils";
import { Badge, Button, Progress, Tabs } from "../components/ui";
import { EmptyState, ErrorState, LoadingState, PageHeader, Panel, useResource } from "./pageUtils";

export function InvestorDetailPage() {
  const { id = "" } = useParams();
  const [tab, setTab] = useState("thesis");
  const load = useCallback(() => api.investors.get(id), [id]);
  const { data: investor, loading, error, refresh } = useResource(load);

  if (loading) return <LoadingState label="Loading investor profile" />;
  if (error) return <ErrorState message={error} onRetry={refresh} />;
  if (!investor) return <EmptyState title="Investor not found" description="The requested investor profile is unavailable or has not been crawled yet." />;

  const contactLinks = Object.entries(investor.social_links ?? {});

  return (
    <div className="page-shell">
      <PageHeader
        eyebrow={titleize(investor.investor_type)}
        title={investor.name}
        description={investor.description ?? "Investor profile built from crawled public sources and AI extraction."}
        action={
          <Link to="/investors">
            <Button variant="outline"><ArrowLeft className="h-4 w-4" /> Back to investors</Button>
          </Link>
        }
      />

      <div className="grid gap-6 xl:grid-cols-[0.8fr_1.2fr]">
        <Panel>
          <div className="grid h-16 w-16 place-items-center rounded-3xl bg-forest text-gold">
            <UsersRound className="h-8 w-8" />
          </div>
          <div className="mt-5 space-y-4">
            <div>
              <div className="mb-2 flex justify-between text-sm">
                <span className="text-muted-foreground">Confidence</span>
                <span className="font-bold text-forest">{scorePercent(investor.confidence_score)}%</span>
              </div>
              <Progress value={scorePercent(investor.confidence_score)} />
            </div>
            <div className="grid gap-3 text-sm">
              <p><span className="font-semibold text-forest">Check size:</span> {formatCurrency(investor.check_size_min)} - {formatCurrency(investor.check_size_max)}</p>
              <p><span className="font-semibold text-forest">Last crawled:</span> {formatDate(investor.last_crawled_at)}</p>
              <p><span className="font-semibold text-forest">Geographies:</span> {investor.geographies.length ? investor.geographies.join(", ") : "Not captured"}</p>
            </div>
            <div className="flex flex-wrap gap-2">
              {investor.stages.map((stage) => <Badge key={stage} variant="gold">{titleize(stage)}</Badge>)}
              {investor.sectors.map((sector) => <Badge key={sector} variant="outline">{sector}</Badge>)}
            </div>
            <div className="space-y-2 text-sm">
              {investor.website ? (
                <a className="flex items-center gap-2 font-semibold text-forest" href={investor.website} target="_blank" rel="noreferrer">
                  <Globe2 className="h-4 w-4" /> {investor.domain ?? investor.website}
                </a>
              ) : null}
              {investor.public_email ? (
                <a className="flex items-center gap-2 font-semibold text-forest" href={`mailto:${investor.public_email}`}>
                  <Mail className="h-4 w-4" /> {investor.public_email}
                </a>
              ) : null}
              {contactLinks.map(([name, href]) => (
                <a key={name} className="flex items-center gap-2 font-semibold text-forest" href={href} target="_blank" rel="noreferrer">
                  <ExternalLink className="h-4 w-4" /> {titleize(name)}
                </a>
              ))}
            </div>
          </div>
        </Panel>

        <Panel>
          <Tabs
            value={tab}
            onValueChange={setTab}
            items={[
              {
                value: "thesis",
                label: "Thesis",
                content: (
                  <div className="space-y-5">
                    <div>
                      <h3 className="font-display text-2xl font-bold text-forest">Investment thesis</h3>
                      <p className="mt-3 whitespace-pre-wrap text-sm leading-7 text-foreground/80">
                        {investor.investment_thesis ?? "No thesis extracted yet. Run thesis update or recrawl jobs to enrich this profile."}
                      </p>
                    </div>
                    <div>
                      <h4 className="font-semibold text-forest">Application process</h4>
                      <p className="mt-2 text-sm leading-6 text-muted-foreground">{investor.application_process ?? "No application process captured."}</p>
                    </div>
                  </div>
                ),
              },
              {
                value: "partners",
                label: "Partners",
                content: investor.partners?.length ? (
                  <div className="grid gap-4 md:grid-cols-2">
                    {investor.partners.map((partner) => (
                      <div key={partner.id} className="rounded-2xl bg-white/55 p-4">
                        <p className="font-semibold text-forest">{partner.name}</p>
                        <p className="text-sm text-gold">{partner.title ?? "Partner"}</p>
                        <p className="mt-2 line-clamp-4 text-sm text-muted-foreground">{partner.bio ?? "No bio captured."}</p>
                        <div className="mt-3 flex flex-wrap gap-2">
                          {partner.focus_areas.map((area) => <Badge key={area} variant="sage">{area}</Badge>)}
                        </div>
                      </div>
                    ))}
                  </div>
                ) : (
                  <EmptyState title="No partners captured" description="Partner extraction results will appear here after crawling team pages." />
                ),
              },
              {
                value: "portfolio",
                label: "Portfolio",
                content: investor.portfolio_companies?.length ? (
                  <div className="space-y-3">
                    {investor.portfolio_companies.map((company) => (
                      <div key={company.id} className="rounded-2xl bg-white/55 p-4">
                        <p className="font-semibold text-forest">{company.name}</p>
                        <p className="mt-1 text-sm text-muted-foreground">{company.description ?? "No description captured."}</p>
                        <div className="mt-3 flex flex-wrap gap-2">
                          {company.sector ? <Badge variant="sage">{company.sector}</Badge> : null}
                          {company.stage_at_investment ? <Badge variant="outline">{titleize(company.stage_at_investment)}</Badge> : null}
                          {company.investment_date ? <Badge variant="gold">{company.investment_date}</Badge> : null}
                        </div>
                      </div>
                    ))}
                  </div>
                ) : (
                  <EmptyState title="No portfolio companies" description="Portfolio detection jobs will populate comparable investments and sector evidence." />
                ),
              },
              {
                value: "sources",
                label: "Sources",
                content: (
                  <div className="space-y-5">
                    <div>
                      <h3 className="font-display text-2xl font-bold text-forest">Source URLs</h3>
                      {investor.source_urls.length ? (
                        <div className="mt-3 space-y-2">
                          {investor.source_urls.map((source) => (
                            <a key={source} href={source} target="_blank" rel="noreferrer" className="flex items-center gap-2 rounded-2xl bg-white/55 p-3 text-sm font-semibold text-forest">
                              <ExternalLink className="h-4 w-4" /> {source}
                            </a>
                          ))}
                        </div>
                      ) : (
                        <EmptyState title="No sources attached" description="Crawl records and extracted source URLs will be listed for auditability." />
                      )}
                    </div>
                    {investor.news_urls.length ? (
                      <div>
                        <h4 className="font-semibold text-forest">News URLs</h4>
                        <div className="mt-2 space-y-2">
                          {investor.news_urls.map((source) => (
                            <a key={source} href={source} target="_blank" rel="noreferrer" className="block text-sm text-muted-foreground underline decoration-gold underline-offset-4">
                              {source}
                            </a>
                          ))}
                        </div>
                      </div>
                    ) : null}
                  </div>
                ),
              },
            ]}
          />
        </Panel>
      </div>
    </div>
  );
}
