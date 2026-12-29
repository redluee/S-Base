import { notFoundOn404, serverApi } from "@/lib/server-api";
import { MinorSprintDetailClient } from "./client";
import { pageId } from "@/lib/page-id";

export default async function MinorSprintDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const sprintId = pageId(id);

  const [sprint, storyTypes] = await Promise.all([
    notFoundOn404(serverApi.minor.sprints.get(sprintId)),
    serverApi.minor.storyTypes.list(),
  ]);

  return <MinorSprintDetailClient initialSprint={sprint} initialStoryTypes={storyTypes} />;
}
