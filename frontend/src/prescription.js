/** @type {Record<string, string>} */
export const timing = { BEFORE_MEAL: "Before meals", WITH_MEAL: "With meals", AFTER_MEAL: "After meals" };
export const doses = [["morningDose", "Morning"], ["afternoonDose", "Afternoon"], ["nightDose", "Night"]];

/** @param {Record<string, string | null | undefined>} medicine */
export function prescriptionInstructions(medicine) {
  const schedule = doses.flatMap(([field, label]) => {
    const dose = medicine[field]?.trim();
    return dose ? [`${label} ${dose}`] : [];
  });
  return [...schedule, timing[medicine.mealTiming ?? ""], medicine.instructions].filter(Boolean).join(" · ");
}
