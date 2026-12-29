import { redirect } from "next/navigation";

/** The form is a window on the page with projects; this keeps older links working. */
export default async function NewProjectPage({ searchParams }: { searchParams: Promise<{ edit?: string }> }) {
  const id = Number((await searchParams).edit);
  redirect(id ? `/cashflow/projects?edit=${id}` : "/cashflow/projects?new=1");
}
