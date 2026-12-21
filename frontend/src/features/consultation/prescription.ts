export const timing: Record<string, string> = {
  BEFORE_MEAL: "Before meals",
  WITH_MEAL: "With meals",
  AFTER_MEAL: "After meals",
};
export const doses = [
  ["morningDose", "Morning"],
  ["afternoonDose", "Afternoon"],
  ["nightDose", "Night"],
] as const;

export function prescriptionInstructions(medicine: {
  morningDose?: string | null;
  afternoonDose?: string | null;
  nightDose?: string | null;
  mealTiming?: string | null;
  instructions?: string | null;
}) {
  const schedule = doses.flatMap(([field, label]) => {
    const dose = medicine[field]?.trim();
    return dose ? [`${label} ${dose}`] : [];
  });
  return [...schedule, timing[medicine.mealTiming ?? ""], medicine.instructions]
    .filter(Boolean)
    .join(" · ");
}
