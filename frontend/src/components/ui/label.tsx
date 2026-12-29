"use client"

import * as React from "react"

import { cn } from "@/lib/utils"

const LABEL_TEXT = "flex items-center gap-2 text-sm leading-none font-medium select-none"

function Label({ className, ...props }: React.ComponentProps<"label">) {
  return (
    <label
      data-slot="label"
      className={cn(
        LABEL_TEXT,
        "group-data-[disabled=true]:pointer-events-none group-data-[disabled=true]:opacity-50 peer-disabled:cursor-not-allowed peer-disabled:opacity-50",
        className
      )}
      {...props}
    />
  )
}

/** The text of a `<label>` that wraps its own field, for fields without an id. */
function LabelText({ className, ...props }: React.ComponentProps<"span">) {
  return <span className={cn(LABEL_TEXT, className)} {...props} />
}

export { Label, LabelText }
