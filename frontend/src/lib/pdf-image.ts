const PDF_IMAGE_TYPES = ["image/jpeg", "image/png"];

/** The PDF renderer reads only JPEG and PNG; other formats (WebP, AVIF, GIF) are redrawn as PNG. */
export async function toPdfImage(blob: Blob): Promise<Blob | null> {
  if (PDF_IMAGE_TYPES.includes(blob.type)) return blob;
  const bitmap = await createImageBitmap(blob);
  const canvas = document.createElement("canvas");
  canvas.width = bitmap.width;
  canvas.height = bitmap.height;
  canvas.getContext("2d")?.drawImage(bitmap, 0, 0);
  bitmap.close();
  return new Promise((resolve) => canvas.toBlob(resolve, "image/png"));
}
