import type { Doctor } from "../../lib/types";
import { ErrorBox, name, money } from "../../components/ui/WorkspaceDetails";
export default function Doctors({
  doctors,
  book,
  error,
}: {
  doctors: Doctor[];
  book: (doctor: Doctor) => void;
  error: string;
}) {
  return (
    <>
      <ErrorBox error={error} />
      <div className="doctor-grid">
        {doctors.map((d) => (
          <article className="doctor" key={d.id}>
            <div className="doctor-avatar">{name(d).slice(0, 1)}</div>
            <p className="specialty">{d.specialization}</p>
            <h2>Dr. {name(d)}</h2>
            {d.demo && <p className="status">Demo doctor</p>}
            <p>{d.yearsOfExperience} years of experience</p>
            <p>{money(d.consultationFee)} consultation fee</p>
            <button className="text-button" onClick={() => book(d)}>
              See available times →
            </button>
          </article>
        ))}
      </div>
      {!doctors.length && <p className="empty">No doctors available.</p>}
    </>
  );
}
