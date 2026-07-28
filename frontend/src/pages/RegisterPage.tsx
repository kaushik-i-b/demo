import { FormEvent, useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import { ArrowRight, BrainCircuit, CheckCircle2 } from "lucide-react";
import { useAuth } from "../lib/auth";
import { Button, Input, Label, Spinner } from "../components/ui";

export function RegisterPage() {
  const { register, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  if (isAuthenticated) return <Navigate to="/dashboard" replace />;

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError("");
    setLoading(true);
    try {
      await register({ full_name: fullName, email, password });
      navigate("/startup");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to create account");
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="atmosphere grid min-h-screen place-items-center px-4 py-10">
      <div className="relative z-10 grid w-full max-w-6xl items-center gap-10 lg:grid-cols-[1fr_1fr]">
        <section className="animate-fade-up">
          <div className="mb-6 inline-flex items-center gap-3 rounded-full bg-forest px-4 py-2 text-sm font-bold text-gold">
            <BrainCircuit className="h-4 w-4" />
            FundRaise AI
          </div>
          <h1 className="font-display text-5xl font-black leading-tight text-forest sm:text-7xl">
            Build your investor intelligence layer.
          </h1>
          <p className="mt-5 max-w-xl text-lg leading-8 text-forest/75">
            Create a workspace, describe your startup, and let the system discover investor domains, score matches, and prepare personalized outreach.
          </p>
          <div className="mt-8 space-y-3">
            {["Structured profile and document upload", "AI summary with readiness cues", "CRM pipeline from first touch to invested"].map((item) => (
              <p key={item} className="flex items-center gap-3 text-sm font-semibold text-forest">
                <CheckCircle2 className="h-5 w-5 text-gold" />
                {item}
              </p>
            ))}
          </div>
        </section>

        <section className="glass-panel animate-fade-up rounded-[2rem] p-6 [animation-delay:120ms]">
          <h2 className="font-display text-3xl font-bold text-forest">Create account</h2>
          <p className="mt-1 text-sm text-muted-foreground">Start with your founder profile.</p>

          <form className="mt-6 space-y-4" onSubmit={onSubmit}>
            <div className="space-y-2">
              <Label htmlFor="full-name">Full name</Label>
              <Input id="full-name" value={fullName} onChange={(event) => setFullName(event.target.value)} required />
            </div>
            <div className="space-y-2">
              <Label htmlFor="register-email">Email</Label>
              <Input id="register-email" type="email" value={email} onChange={(event) => setEmail(event.target.value)} required />
            </div>
            <div className="space-y-2">
              <Label htmlFor="register-password">Password</Label>
              <Input
                id="register-password"
                type="password"
                minLength={8}
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                required
              />
            </div>
            {error ? <p className="rounded-2xl bg-destructive/10 p-3 text-sm font-medium text-destructive">{error}</p> : null}
            <Button className="w-full" size="lg" type="submit" disabled={loading}>
              {loading ? <Spinner label="Creating account" /> : <>Create workspace <ArrowRight className="h-4 w-4" /></>}
            </Button>
          </form>

          <p className="mt-6 text-center text-sm text-muted-foreground">
            Already have an account?{" "}
            <Link className="font-bold text-forest underline decoration-gold decoration-2 underline-offset-4" to="/login">
              Sign in
            </Link>
          </p>
        </section>
      </div>
    </main>
  );
}
