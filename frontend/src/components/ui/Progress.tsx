import { cn } from "../../lib/utils";

export function Progress({ value, className }: { value: number; className?: string }) {
  const safeValue = Math.max(0, Math.min(100, value));
  return (
    <div className={cn("h-2 overflow-hidden rounded-full bg-primary/10", className)} role="progressbar" aria-valuenow={safeValue}>
      <div
        className="h-full rounded-full bg-gradient-to-r from-forest to-gold transition-all duration-500"
        style={{ width: `${safeValue}%` }}
      />
    </div>
  );
}
