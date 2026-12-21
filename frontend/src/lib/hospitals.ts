import type { Api } from "./api";
import { getEndpoint } from "./api";
import type { Hospital } from "./types";
import placeholder from "../assets/care-garden.jpg";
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
  return placeholder;
}
