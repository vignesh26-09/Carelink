const bloodGroups = [
  "A+",
  "A-",
  "B+",
  "B-",
  "AB+",
  "AB-",
  "O+",
  "O-",
  "Unknown",
];

export default function PatientDetailsFields({
  validatePhone = false,
  bloodGroup,
  emergencyContact,
}: {
  validatePhone?: boolean;
  bloodGroup?: string;
  emergencyContact?: string;
}) {
  return (
    <>
      <label>
        Blood group
        <select name="bloodGroup" defaultValue={bloodGroup ?? ""} required>
          <option value="">Choose your blood group</option>
          {bloodGroups.map((group) => (
            <option key={group}>{group}</option>
          ))}
        </select>
      </label>
      <label>
        Emergency contact
        <input
          name="emergencyContact"
          type="tel"
          defaultValue={emergencyContact}
          required
          maxLength={
            validatePhone || emergencyContact !== undefined ? 32 : undefined
          }
          pattern={
            validatePhone
              ? "(?=(?:[^0-9]*[0-9]){7})[0-9+\\(\\). \\-]+"
              : undefined
          }
          title={
            validatePhone
              ? "Enter an emergency phone number with at least seven digits."
              : undefined
          }
        />
      </label>
    </>
  );
}
