import { t } from "@/lib/lang";

export function shareUrl(origin: string, token: string): string {
  return `${origin}/m/${token}`;
}

export function shareMessage(title: string, url: string, allowUpload: boolean): string {
  return t(allowUpload ? "photos.share.messageUpload" : "photos.share.message", { title, url });
}

export function whatsappUrl(message: string): string {
  return `https://wa.me/?text=${encodeURIComponent(message)}`;
}
