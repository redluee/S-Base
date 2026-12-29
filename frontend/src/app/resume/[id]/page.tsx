import { notFoundOn404, serverApi } from "@/lib/server-api";
import { ResumeEditorClient } from "./client";
import { pageId } from "@/lib/page-id";

export default async function ResumeEditorPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const resumeId = pageId(id);

  const [full, experiences, educations] = await Promise.all([
    notFoundOn404(serverApi.resume.resumes.get(resumeId)),
    serverApi.resume.experiences.list(),
    serverApi.resume.educations.list(),
  ]);

  return <ResumeEditorClient initial={full} experiences={experiences} educations={educations} />;
}
