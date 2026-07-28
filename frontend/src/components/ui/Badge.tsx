import { cn } from "../../lib/utils";

type BadgeVariant = "default" | "sage" | "gold" | "outline" | "danger";

const variants: Record<BadgeVariant, string> = {
  default: "bg-primary text-primary-foreground",
  sage: "bg-sage text-forest",
  gold: "bg-gold/20 text-forest ring-1 ring-gold/40",
  outline: "border border-border bg-white/50 text-foreground",
  danger: "bg-destructive/12 text-destructive ring-1 ring-destructive/20",
};

export function Badge({
  className,
  variant = "default",
  ...props
}: React.HTMLAttributes<HTMLSpanElement> & { variant?: BadgeVariant }) {
  return (
    <span
      className={cn("inline-flex items-center rounded-full px-2.5 py-1 text-xs font-semibold", variants[variant], className)}
      {...props}
    />
  );
}
