import type { Api } from "./api";
import { getEndpoint } from "./api";
import type { Doctor, Schemas } from "./types";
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
  return (page.content ?? []).flatMap((row) => {
    const mapped = toDoctor(row);
    return mapped ? [mapped] : [];
  });
}
export function toDoctor(
  row: Schemas["PublicDoctorSummary"] & { modes?: string[] },
): Doctor | null {
  return row.id && row.name && row.specialty
    ? {
        id: row.membershipId ?? row.id,
        publicId: row.id,
        membershipId: row.membershipId,
        fullName: row.name,
        specialization: row.specialty,
        consultationFee: Number(row.fee ?? 0),
        yearsOfExperience: row.experience,
        hospitalName: row.hospital,
        languages: row.languages,
        photo: row.photo,
        modes: row.modes,
        nextAvailableDate: row.nextAvailableDate,
      }
    : null;
}
