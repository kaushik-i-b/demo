import { FormEvent, useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import { ArrowRight, BrainCircuit, ShieldCheck, Sparkles } from "lucide-react";
import { useAuth } from "../lib/auth";
import { Button, Input, Label, Spinner } from "../components/ui";

export function LoginPage() {
  const { login, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState("demo@fundraise.ai");
  const [password, setPassword] = useState("DemoPass123!");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  if (isAuthenticated) return <Navigate to="/dashboard" replace />;

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError("");
    setLoading(true);
    try {
      await login(email, password);
      navigate("/dashboard");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to sign in");
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="atmosphere grid min-h-screen place-items-center px-4 py-10">
      <div className="relative z-10 grid w-full max-w-6xl items-center gap-10 lg:grid-cols-[1.15fr_0.85fr]">
        <section className="animate-fade-up">
          <div className="mb-8 inline-flex items-center gap-2 rounded-full border border-gold/30 bg-gold/15 px-4 py-2 text-sm font-bold text-forest">
            <Sparkles className="h-4 w-4" />
            Explainable investor discovery
          </div>
          <h1 className="font-display text-6xl font-black leading-[0.92] tracking-tight text-forest sm:text-7xl lg:text-8xl">
            FundRaise AI
          </h1>
          <p className="mt-6 max-w-2xl text-balance text-lg leading-8 text-forest/78">
            Discover aligned investors, understand why they fit, and move every relationship from prospect to close with a focused fundraising operating system.
          </p>
          <div className="mt-8 grid max-w-2xl gap-3 sm:grid-cols-3">
            {["Knowledge graph discovery", "Explainable match scores", "Pipeline-ready outreach"].map((item) => (
              <div key={item} className="rounded-2xl border border-white/50 bg-white/35 p-4 text-sm font-semibold text-forest backdrop-blur">
                {item}
              </div>
            ))}
          </div>
        </section>

        <section className="glass-panel animate-fade-up rounded-[2rem] p-6 [animation-delay:120ms]">
          <div className="mb-6 flex items-center gap-3">
            <div className="grid h-12 w-12 place-items-center rounded-2xl bg-forest text-gold">
              <BrainCircuit className="h-6 w-6" />
            </div>
            <div>
              <h2 className="font-display text-3xl font-bold text-forest">Welcome back</h2>
              <p className="text-sm text-muted-foreground">Sign in to your fundraising workspace.</p>
            </div>
          </div>

          <form className="space-y-4" onSubmit={onSubmit}>
            <div className="space-y-2">
              <Label htmlFor="email">Email</Label>
              <Input id="email" type="email" value={email} onChange={(event) => setEmail(event.target.value)} required />
            </div>
            <div className="space-y-2">
              <Label htmlFor="password">Password</Label>
              <Input id="password" type="password" value={password} onChange={(event) => setPassword(event.target.value)} required />
            </div>
            {error ? <p className="rounded-2xl bg-destructive/10 p-3 text-sm font-medium text-destructive">{error}</p> : null}
            <Button className="w-full" size="lg" type="submit" disabled={loading}>
              {loading ? <Spinner label="Signing in" /> : <>Sign in <ArrowRight className="h-4 w-4" /></>}
            </Button>
          </form>

          <div className="mt-6 flex items-center justify-between gap-3 rounded-2xl bg-sage/70 p-4 text-sm">
            <span className="flex items-center gap-2 font-semibold text-forest">
              <ShieldCheck className="h-4 w-4" />
              JWT-secured workspace
            </span>
            <Link className="font-bold text-forest underline decoration-gold decoration-2 underline-offset-4" to="/register">
              Create account
            </Link>
          </div>
        </section>
      </div>
    </main>
  );
}
