import { useState } from "react";
import { NavLink, Outlet, useLocation } from "react-router-dom";
import {
  BarChart3,
  BrainCircuit,
  Compass,
  KanbanSquare,
  LayoutDashboard,
  LogOut,
  Mail,
  Menu,
  Search,
  Settings,
  Sparkles,
  Target,
  UserRoundCog,
  UsersRound,
  X,
} from "lucide-react";
import { useAuth } from "../../lib/auth";
import { cn, initials } from "../../lib/utils";
import { Button } from "../ui";

const navItems = [
  { to: "/dashboard", label: "Dashboard", icon: LayoutDashboard },
  { to: "/startup", label: "Startup", icon: UserRoundCog },
  { to: "/discover", label: "Discover", icon: Compass },
  { to: "/investors", label: "Investors", icon: UsersRound },
  { to: "/matches", label: "Matches", icon: Target },
  { to: "/pipeline", label: "Pipeline", icon: KanbanSquare },
  { to: "/outreach", label: "Outreach", icon: Mail },
  { to: "/recommendations", label: "Recommendations", icon: Sparkles },
  { to: "/searches", label: "Searches", icon: Search },
  { to: "/sourcing", label: "Sourcing", icon: Compass },
  { to: "/gmail", label: "Gmail", icon: Mail },
  { to: "/smart-replies", label: "Smart Replies", icon: Sparkles },
  { to: "/search", label: "Search", icon: Search },
  { to: "/admin", label: "Admin", icon: Settings },
];

function navItemIsActive(pathname: string, to: string): boolean {
  if (to === "/dashboard") return pathname === "/" || pathname.startsWith("/dashboard");
  if (to === "/search") return pathname === "/search" || pathname.startsWith("/search?");
  if (to === "/searches") return pathname === "/searches" || pathname.startsWith("/searches/");
  if (to === "/sourcing") return pathname === "/sourcing" || pathname.startsWith("/sourcing/");
  return pathname === to || pathname.startsWith(`${to}/`);
}

function SidebarContent({ onNavigate }: { onNavigate?: () => void }) {
  const { user, logout } = useAuth();
  const location = useLocation();

  return (
    <div className="flex h-full flex-col">
      <div className="px-5 py-6">
        <NavLink to="/dashboard" onClick={onNavigate} className="flex items-center gap-3">
          <div className="grid h-11 w-11 place-items-center rounded-2xl bg-gold text-forest shadow-sm">
            <BrainCircuit className="h-6 w-6" />
          </div>
          <div>
            <p className="font-display text-2xl font-bold leading-none text-white">FundRaise AI</p>
            <p className="mt-1 text-xs font-semibold uppercase tracking-[0.2em] text-gold">Investor OS</p>
          </div>
        </NavLink>
      </div>

      <nav className="flex-1 space-y-1 px-3">
        {navItems.map(({ to, label, icon: Icon }) => {
          const active = navItemIsActive(location.pathname, to);
          return (
            <NavLink
              key={to}
              to={to}
              onClick={onNavigate}
              className={cn(
                "flex items-center gap-3 rounded-2xl px-3 py-3 text-sm font-semibold transition",
                active ? "bg-white text-forest shadow-sm" : "text-white/78 hover:bg-white/10 hover:text-white",
              )}
            >
              <Icon className="h-4 w-4" />
              {label}
            </NavLink>
          );
        })}
      </nav>

      <div className="m-3 rounded-3xl border border-white/10 bg-white/8 p-3">
        <div className="flex items-center gap-3">
          <div className="grid h-10 w-10 place-items-center rounded-2xl bg-white/90 text-sm font-bold text-forest">
            {initials(user?.full_name || user?.email || "FA")}
          </div>
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-semibold text-white">{user?.full_name ?? "Founder"}</p>
            <p className="truncate text-xs text-white/60">{user?.email}</p>
          </div>
        </div>
        <Button variant="ghost" className="mt-3 w-full justify-start text-white hover:bg-white/10" onClick={logout}>
          <LogOut className="h-4 w-4" />
          Sign out
        </Button>
      </div>
    </div>
  );
}

export function AppShell() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const location = useLocation();
  const current = navItems.find((item) => navItemIsActive(location.pathname, item.to));

  return (
    <div className="min-h-screen">
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-72 bg-forest lg:block">
        <SidebarContent />
      </aside>

      {mobileOpen ? (
        <div className="fixed inset-0 z-50 lg:hidden">
          <button className="absolute inset-0 bg-forest/50" onClick={() => setMobileOpen(false)} aria-label="Close navigation" />
          <aside className="relative h-full w-80 max-w-[86vw] bg-forest shadow-glow">
            <Button
              variant="ghost"
              size="icon"
              className="absolute right-3 top-3 text-white hover:bg-white/10"
              onClick={() => setMobileOpen(false)}
              aria-label="Close navigation"
            >
              <X className="h-5 w-5" />
            </Button>
            <SidebarContent onNavigate={() => setMobileOpen(false)} />
          </aside>
        </div>
      ) : null}

      <main className="lg:pl-72">
        <header className="sticky top-0 z-30 border-b border-white/50 bg-background/72 backdrop-blur-xl">
          <div className="flex h-16 items-center justify-between px-4 sm:px-6 lg:px-8">
            <div className="flex items-center gap-3">
              <Button variant="outline" size="icon" className="lg:hidden" onClick={() => setMobileOpen(true)} aria-label="Open navigation">
                <Menu className="h-5 w-5" />
              </Button>
              <div>
                <p className="text-xs font-semibold uppercase tracking-[0.2em] text-muted-foreground">Workspace</p>
                <h1 className="font-display text-2xl font-bold text-forest">{current?.label ?? "FundRaise AI"}</h1>
              </div>
            </div>
            <div className="hidden items-center gap-2 rounded-full border border-gold/30 bg-gold/15 px-4 py-2 text-sm font-semibold text-forest sm:flex">
              <BarChart3 className="h-4 w-4" />
              Explainable fundraising intelligence
            </div>
          </div>
        </header>

        <div className="px-4 py-6 sm:px-6 lg:px-8">
          <Outlet />
        </div>
      </main>
    </div>
  );
}
