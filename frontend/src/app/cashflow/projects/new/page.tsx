import { redirect } from "next/navigation";

/** The form is a window on the page with projects; this keeps older links working. */
export default function NewProjectPage() {
  redirect("/cashflow/projects?new=1");
}
