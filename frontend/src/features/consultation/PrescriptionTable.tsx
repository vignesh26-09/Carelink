import type { MedicineRow } from "../../lib/types";
import { timing, doses } from "./prescription";
export { prescriptionInstructions } from "./prescription";

export default function PrescriptionTable({
  rows,
  setRows,
}: {
  rows: MedicineRow[];
  setRows: React.Dispatch<React.SetStateAction<MedicineRow[]>>;
}) {
  function add() {
    setRows((current) => [
      ...current,
      {
        id: (current.at(-1)?.id ?? -1) + 1,
        name: "",
        instructions: "",
        morningDose: "",
        afternoonDose: "",
        nightDose: "",
        mealTiming: "",
        quantity: 1,
        unitPrice: "",
      },
    ]);
  }

  function update(id: number, name: keyof MedicineRow, value: string) {
    setRows((current) =>
      current.map((row) => (row.id === id ? { ...row, [name]: value } : row)),
    );
  }

  return (
    <div className="prescription-editor">
      <div className="section-head">
        <div>
          <h5>Medicines</h5>
          <p className="muted">
            Enter the prescribed dose for each applicable time. Leave unused
            times blank.
          </p>
        </div>
        <button
          type="button"
          className="outline"
          disabled={rows.length >= 30}
          onClick={add}
        >
          Add medicine
        </button>
      </div>
      {rows.length ? (
        <div className="table-scroll">
          <table className="prescription-table">
            <caption className="sr-only">Prescribed medicines</caption>
            <thead>
              <tr>
                <th scope="col">Medicine</th>
                {doses.map(([field, label]) => (
                  <th scope="col" key={field}>
                    {label}
                  </th>
                ))}
                <th scope="col">Meals</th>
                <th scope="col">Quantity</th>
                <th scope="col">Unit price (₹)</th>
                <th scope="col">Actions</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row, index) => (
                <tr key={row.id}>
                  <td>
                    <input
                      aria-label={`Medicine name ${index + 1}`}
                      required
                      maxLength={120}
                      placeholder="Name"
                      value={row.name}
                      onChange={(event) =>
                        update(row.id, "name", event.target.value)
                      }
                    />
                    <input
                      aria-label={`Instructions ${index + 1}`}
                      required
                      maxLength={500}
                      placeholder="Strength and instructions"
                      value={row.instructions}
                      onChange={(event) =>
                        update(row.id, "instructions", event.target.value)
                      }
                    />
                  </td>
                  {doses.map(([field, label]) => (
                    <td key={field}>
                      <input
                        aria-label={`${label} dose ${index + 1}`}
                        maxLength={40}
                        value={row[field]}
                        onChange={(event) =>
                          update(row.id, field, event.target.value)
                        }
                      />
                    </td>
                  ))}
                  <td>
                    <select
                      aria-label={`Meal timing ${index + 1}`}
                      value={row.mealTiming}
                      onChange={(event) =>
                        update(row.id, "mealTiming", event.target.value)
                      }
                    >
                      <option value="">Unspecified</option>
                      {Object.entries(timing).map(([value, label]) => (
                        <option key={value} value={value}>
                          {label}
                        </option>
                      ))}
                    </select>
                  </td>
                  <td>
                    <input
                      aria-label={`Quantity ${index + 1}`}
                      type="number"
                      min="1"
                      max="1000"
                      step="1"
                      required
                      value={row.quantity}
                      onChange={(event) =>
                        update(row.id, "quantity", event.target.value)
                      }
                    />
                  </td>
                  <td>
                    <input
                      aria-label={`Unit price ${index + 1}`}
                      type="number"
                      min="0"
                      max="100000"
                      step=".01"
                      required
                      value={row.unitPrice}
                      onChange={(event) =>
                        update(row.id, "unitPrice", event.target.value)
                      }
                    />
                  </td>
                  <td>
                    <button
                      type="button"
                      className="text-button"
                      aria-label={`Remove medicine ${index + 1}`}
                      onClick={() =>
                        setRows((current) =>
                          current.filter((item) => item.id !== row.id),
                        )
                      }
                    >
                      Remove
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <p className="empty">No medicines added.</p>
      )}
    </div>
  );
}
