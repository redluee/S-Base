"use client";

import * as React from "react";
import { InlineAlert, PageAlert } from "@/components/ui/inline-alert";

interface ActionErrorState {
  error: string | null;
  clear: () => void;
}

const ActionErrorContext = React.createContext<ActionErrorState | null>(null);

interface ActionErrorScopeProps {
  state: ActionErrorState;
  className?: string;
  children: React.ReactNode;
}

/**
 * The outer element of a page. Shows the message of a failed action, given by `useActionError()`, on the
 * page and in every window opened inside it: an open window covers the message of the page.
 */
function ActionErrorScope({ state, className, children }: ActionErrorScopeProps) {
  return (
    <ActionErrorContext.Provider value={state}>
      <div className={className}>
        <PageAlert>{state.error}</PageAlert>
        {children}
      </div>
    </ActionErrorContext.Provider>
  );
}

/**
 * The message inside a window. A window starts without the message of an earlier action. It lies over the lower edge,
 * unless the window gives it a place of its own (`inFlow`), so that it does not cover the buttons there.
 */
function WindowActionError({ open = true, inFlow, className }: { open?: boolean; inFlow?: boolean; className?: string }) {
  const state = React.useContext(ActionErrorContext);
  const clear = state?.clear;
  React.useEffect(() => {
    if (open) clear?.();
  }, [open, clear]);
  if (!open || !state?.error) return null;
  if (inFlow) return <InlineAlert className={className}>{state.error}</InlineAlert>;
  return (
    <div className="fixed inset-x-4 bottom-4 z-10 mx-auto w-fit max-w-md rounded-lg bg-background shadow-lg">
      <InlineAlert>{state.error}</InlineAlert>
    </div>
  );
}

export { ActionErrorScope, WindowActionError };
