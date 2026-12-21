import assert from "node:assert/strict";
import { test } from "vitest";
import { prescriptionInstructions } from "../src/features/consultation/prescription";

test("prescription directions retain each time and meal instruction", () => {
  assert.equal(
    prescriptionInstructions({
      morningDose: "A",
      afternoonDose: "B",
      nightDose: "C",
      mealTiming: "AFTER_MEAL",
      instructions: "Additional instructions",
    }),
    "Morning A · Afternoon B · Night C · After meals · Additional instructions",
  );
});

test("prescription directions support historical medicine records and omitted doses", () => {
  assert.equal(
    prescriptionInstructions({ instructions: "Original directions" }),
    "Original directions",
  );
  assert.equal(
    prescriptionInstructions({
      morningDose: " ",
      nightDose: null,
      mealTiming: "",
    }),
    "",
  );
});
