import { notFoundOn404, serverApi } from "@/lib/server-api";
import { NewProjectClient } from "./client";
import { pageId } from "@/lib/page-id";
import { dataKey } from "@/lib/data-key";

export default async function NewProjectPage({
  searchParams,
}: {
  searchParams: Promise<{ edit?: string }>;
}) {
  const { edit } = await searchParams;
  const editId = edit ? pageId(edit) : null;
  const [clients, tradeNames, project] = await Promise.all([
    serverApi.cashflow.clients.list(),
    serverApi.cashflow.tradeNames.list(),
    editId ? notFoundOn404(serverApi.cashflow.projects.get(editId)) : Promise.resolve(null),
  ]);
  return (
    <NewProjectClient
      key={dataKey(project)}
      editId={editId}
      initialProject={project}
      initialClients={clients}
      tradeNames={tradeNames}
    />
  );
}
