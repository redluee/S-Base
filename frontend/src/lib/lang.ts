import { commonNl } from "./common-lang";
import { financeImportNl } from "./finance-import-lang";
import { financeNl } from "./finance-lang";
import { financeAccountsNl } from "./finance-accounts-lang";
import { financeActivityNl } from "./finance-activity-lang";
import { financeOverviewNl } from "./finance-overview-lang";
import { financeSettingsNl } from "./finance-settings-lang";
import { financeSubscriptionsNl } from "./finance-subscriptions-lang";
import { minecraftNl } from "./minecraft-lang";
import { minorNl } from "./minor-lang";
import { pulseNl } from "./pulse-lang";
import { cashflowNl } from "./cashflow-lang";
import { recipesNl } from "./recipes-lang";
import { resumeNl } from "./resume-lang";
import { todoNl } from "./todo-lang";
import { notesNl } from "./notes-lang";
import { moviesNl } from "./movies-lang";
import { workoutNl } from "./workout-lang";

const nl: Record<string, string> = {
  ...commonNl,
  ...cashflowNl,
  ...minecraftNl,
  ...minorNl,
  ...pulseNl,
  ...recipesNl,
  ...resumeNl,
  ...workoutNl,
  ...financeNl,
  ...financeImportNl,
  ...financeOverviewNl,
  ...financeActivityNl,
  ...financeSubscriptionsNl,
  ...financeAccountsNl,
  ...financeSettingsNl,
  ...todoNl,
  ...notesNl,
  ...moviesNl,
};

export function t(key: string, params?: Record<string, string>): string {
  let text = nl[key] ?? key;
  if (params) {
    for (const [k, v] of Object.entries(params)) {
      text = text.replaceAll(`{${k}}`, () => v);
    }
  }
  return text;
}
