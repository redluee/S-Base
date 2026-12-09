import { FinanceClient } from "./client";

export default function FinancePage() {
  return (
    <div className="mx-auto w-full max-w-[1240px] px-[clamp(20px,4vw,56px)] pt-[clamp(20px,4vw,56px)] pb-[calc(128px+env(safe-area-inset-bottom))]">
      <FinanceClient />
    </div>
  );
}
