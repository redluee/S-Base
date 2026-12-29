import { notFoundOn404, serverApi } from "@/lib/server-api";
import { MinorSprintDetailClient } from "./client";
import { pageId } from "@/lib/page-id";

export default async function MinorSprintDetailPage({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ present?: string }>;
}) {
  const { id } = await params;
  const { present } = await searchParams;
  const sprintId = pageId(id);

  const [sprint, storyTypes] = await Promise.all([
    notFoundOn404(serverApi.minor.sprints.get(sprintId)),
    serverApi.minor.storyTypes.list(),
  ]);

  return <MinorSprintDetailClient initialSprint={sprint} initialStoryTypes={storyTypes} startPresenting={present === "1"} />;
}
