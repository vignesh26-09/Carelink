import type { Api } from "./api";
import { getEndpoint } from "./api";
import type { Doctor } from "./types";
export async function doctorDirectory(
  api: Api,
  signal?: AbortSignal,
): Promise<Doctor[]> {
  const page = await getEndpoint(
    api,
    "/api/v1/doctors",
    new URLSearchParams({ size: "100" }),
    signal,
  );
  return (page.content ?? []).flatMap((d) =>
    d.id && d.name && d.specialty
      ? [
          {
            id: d.membershipId ?? d.id,
            publicId: d.id,
            membershipId: d.membershipId ?? undefined,
            fullName: d.name,
            specialization: d.specialty,
            consultationFee: Number(d.fee ?? 0),
            yearsOfExperience: d.experience,
            hospitalName: d.hospital ?? undefined,
          },
        ]
      : [],
  );
}
