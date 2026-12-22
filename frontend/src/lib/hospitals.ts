import type { Api } from "./api";
import { getEndpoint } from "./api";
import type { Hospital } from "./types";
import placeholderJpg from "../assets/care-garden.jpg";
import placeholder640Webp from "../assets/care-garden-640.webp";
import placeholder1024Webp from "../assets/care-garden-1024.webp";
import placeholder1600Webp from "../assets/care-garden-1600.webp";
import placeholder640Avif from "../assets/care-garden-640.avif";
import placeholder1024Avif from "../assets/care-garden-1024.avif";
import placeholder1600Avif from "../assets/care-garden-1600.avif";

export const careGardenSources = {
  avif: `${placeholder640Avif} 640w, ${placeholder1024Avif} 1024w, ${placeholder1600Avif} 1600w`,
  webp: `${placeholder640Webp} 640w, ${placeholder1024Webp} 1024w, ${placeholder1600Webp} 1600w`,
  fallback: placeholderJpg,
};

export async function hospitalDirectory(
  api: Api,
  signal?: AbortSignal,
): Promise<Hospital[]> {
  const page = await getEndpoint(
    api,
    "/api/v1/hospitals",
    new URLSearchParams({ size: "100" }),
    signal,
  );
  return (page.content ?? []).flatMap((h) => {
    if (!h.id || !h.slug || !h.name) return [];
    return [
      {
        id: h.slug,
        publicId: h.id,
        name: h.name,
        place: h.address ?? "",
        address: h.address ?? "",
        focus: h.focus ?? "",
        phone: h.phone,
        timezone: h.timezone,
        imageUrl: h.imageUrl,
        hours: h.hours ?? {},
      },
    ];
  });
}

export function hospitalImage(hospital?: Hospital | null): string {
  const value = hospital?.imageUrl;
  if (value && (value.startsWith("/assets/") || /^https:\/\//.test(value)))
    return value;
  return placeholder1024Webp;
}

export function hospitalImageSources(imageUrl?: string | null): {
  avif?: string;
  webp?: string;
  fallback: string;
} {
  if (imageUrl && /^\/assets\/hospitals\/[a-z0-9-]+\.jpg$/i.test(imageUrl)) {
    const base = imageUrl.slice(0, -4);
    return {
      avif: `${base}-400.avif 400w, ${base}-768.avif 768w`,
      webp: `${base}-400.webp 400w, ${base}-768.webp 768w`,
      fallback: imageUrl,
    };
  }
  if (imageUrl && (imageUrl.startsWith("/assets/") || /^https:\/\//.test(imageUrl))) {
    return { fallback: imageUrl };
  }
  return careGardenSources;
}
