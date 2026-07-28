import { cn } from "../../lib/utils";

export interface TabItem {
  value: string;
  label: string;
  content: React.ReactNode;
}

export function Tabs({
  value,
  onValueChange,
  items,
  className,
}: {
  value: string;
  onValueChange: (value: string) => void;
  items: TabItem[];
  className?: string;
}) {
  const active = items.find((item) => item.value === value) ?? items[0];

  return (
    <div className={className}>
      <div className="flex flex-wrap gap-2 rounded-2xl bg-primary/8 p-1">
        {items.map((item) => (
          <button
            key={item.value}
            className={cn(
              "rounded-xl px-4 py-2 text-sm font-semibold transition",
              active.value === item.value ? "bg-white text-forest shadow-sm" : "text-muted-foreground hover:text-forest",
            )}
            onClick={() => onValueChange(item.value)}
            type="button"
          >
            {item.label}
          </button>
        ))}
      </div>
      <div className="mt-5">{active.content}</div>
    </div>
  );
}
