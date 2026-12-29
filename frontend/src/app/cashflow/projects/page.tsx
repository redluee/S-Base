import { serverApi } from "@/lib/server-api";
import { ProjectsClient } from "./client";

export const metadata = { title: "Projecten — Cashflow" };

export default async function ProjectsPage() {
  const [projects, clients, tradeNames] = await Promise.all([
    serverApi.cashflow.projects.list(),
    serverApi.cashflow.clients.list(),
    serverApi.cashflow.tradeNames.list(),
  ]);
  return <ProjectsClient initialProjects={projects} clients={clients} tradeNames={tradeNames} />;
}
