import { Navigate, Route, Routes, useLocation } from "react-router-dom";
import { AppShell } from "./components/layout/AppShell";
import { Spinner, ToastProvider } from "./components/ui";
import { useAuth } from "./lib/auth";
import { AdminPage } from "./pages/AdminPage";
import { DashboardPage } from "./pages/DashboardPage";
import { DiscoveryPage } from "./pages/DiscoveryPage";
import { InvestorDetailPage } from "./pages/InvestorDetailPage";
import { InvestorsPage } from "./pages/InvestorsPage";
import { LoginPage } from "./pages/LoginPage";
import { MatchesPage } from "./pages/MatchesPage";
import { OutreachPage } from "./pages/OutreachPage";
import { PipelineDetailPage } from "./pages/PipelineDetailPage";
import { PipelinePage } from "./pages/PipelinePage";
import { RecommendationsPage } from "./pages/RecommendationsPage";
import { RegisterPage } from "./pages/RegisterPage";
import { GmailPage } from "./pages/GmailPage";
import { SearchPage } from "./pages/SearchPage";
import { SearchBuilderPage } from "./pages/SearchBuilderPage";
import { SearchProfilesPage } from "./pages/SearchProfilesPage";
import { SmartRepliesPage } from "./pages/SmartRepliesPage";
import { SourcingJobsPage } from "./pages/SourcingJobsPage";
import { SourcingPlanPage } from "./pages/SourcingPlanPage";
import { SourcingProgressPage } from "./pages/SourcingProgressPage";
import { StartupProfilePage } from "./pages/StartupProfilePage";

function ProtectedRoute() {
  const { isAuthenticated, isLoading } = useAuth();
  const location = useLocation();

  if (isLoading) {
    return (
      <div className="grid min-h-screen place-items-center">
        <Spinner label="Restoring secure session" />
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  return <AppShell />;
}

function NotFound() {
  return (
    <div className="page-shell grid min-h-[60vh] place-items-center text-center">
      <div>
        <p className="text-xs font-bold uppercase tracking-[0.24em] text-gold">404</p>
        <h1 className="mt-3 font-display text-5xl font-bold text-forest">Page not found</h1>
        <p className="mt-3 text-muted-foreground">The requested FundRaise AI workspace route does not exist.</p>
      </div>
    </div>
  );
}

export default function App() {
  return (
    <ToastProvider>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route element={<ProtectedRoute />}>
          <Route index element={<Navigate to="/dashboard" replace />} />
          <Route path="/dashboard" element={<DashboardPage />} />
          <Route path="/startup" element={<StartupProfilePage />} />
          <Route path="/discover" element={<DiscoveryPage />} />
          <Route path="/investors" element={<InvestorsPage />} />
          <Route path="/investors/:id" element={<InvestorDetailPage />} />
          <Route path="/matches" element={<MatchesPage />} />
          <Route path="/pipeline" element={<PipelinePage />} />
          <Route path="/pipeline/:id" element={<PipelineDetailPage />} />
          <Route path="/outreach" element={<OutreachPage />} />
          <Route path="/recommendations" element={<RecommendationsPage />} />
          <Route path="/search" element={<SearchPage />} />
          <Route path="/searches" element={<SearchProfilesPage />} />
          <Route path="/searches/new" element={<SearchBuilderPage />} />
          <Route path="/searches/:id" element={<SearchBuilderPage />} />
          <Route path="/sourcing" element={<SourcingJobsPage />} />
          <Route path="/sourcing/:jobId" element={<SourcingProgressPage />} />
          <Route path="/sourcing/:jobId/plan" element={<SourcingPlanPage />} />
          <Route path="/gmail" element={<GmailPage />} />
          <Route path="/smart-replies" element={<SmartRepliesPage />} />
          <Route path="/admin" element={<AdminPage />} />
          <Route path="*" element={<NotFound />} />
        </Route>
      </Routes>
    </ToastProvider>
  );
}
