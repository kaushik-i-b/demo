import { createContext, useCallback, useContext, useMemo, useState } from "react";
import { CheckCircle2, Info, X, XCircle } from "lucide-react";
import { Button } from "./Button";
import { cn } from "../../lib/utils";

type ToastVariant = "success" | "error" | "info";

interface ToastMessage {
  id: string;
  title: string;
  description?: string;
  variant: ToastVariant;
}

interface ToastContextValue {
  toast: (message: Omit<ToastMessage, "id">) => void;
}

const ToastContext = createContext<ToastContextValue | undefined>(undefined);

const icons = {
  success: CheckCircle2,
  error: XCircle,
  info: Info,
};

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [messages, setMessages] = useState<ToastMessage[]>([]);

  const dismiss = useCallback((id: string) => {
    setMessages((current) => current.filter((message) => message.id !== id));
  }, []);

  const toast = useCallback(
    (message: Omit<ToastMessage, "id">) => {
      const id = crypto.randomUUID();
      setMessages((current) => [...current, { ...message, id }]);
      window.setTimeout(() => dismiss(id), 5200);
    },
    [dismiss],
  );

  const value = useMemo(() => ({ toast }), [toast]);

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div className="fixed right-4 top-4 z-[60] flex w-[calc(100vw-2rem)] max-w-sm flex-col gap-3">
        {messages.map((message) => {
          const Icon = icons[message.variant];
          return (
            <div
              key={message.id}
              className={cn(
                "rounded-2xl border bg-white/90 p-4 shadow-lift backdrop-blur animate-fade-up",
                message.variant === "error" ? "border-destructive/25" : "border-border",
              )}
            >
              <div className="flex gap-3">
                <Icon className={cn("mt-0.5 h-5 w-5", message.variant === "error" ? "text-destructive" : "text-forest")} />
                <div className="min-w-0 flex-1">
                  <p className="font-semibold text-forest">{message.title}</p>
                  {message.description ? <p className="mt-1 text-sm text-muted-foreground">{message.description}</p> : null}
                </div>
                <Button variant="ghost" size="icon" className="h-8 w-8" onClick={() => dismiss(message.id)}>
                  <X className="h-4 w-4" />
                </Button>
              </div>
            </div>
          );
        })}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast() {
  const context = useContext(ToastContext);
  if (!context) {
    throw new Error("useToast must be used inside ToastProvider");
  }
  return context;
}
