import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
} from "recharts";
export function Chart({
  title,
  points,
}: {
  title: string;
  points: { label: string; value: number }[];
}) {
  return (
    <figure className="ui-chart">
      <figcaption>{title}</figcaption>
      <div aria-hidden="true" className="ui-chart-visual">
        <ResponsiveContainer width="100%" height={220}>
          <BarChart data={points} accessibilityLayer={false}>
            <CartesianGrid stroke="var(--line)" vertical={false} />
            <XAxis dataKey="label" tick={{ fill: "var(--muted)" }} />
            <YAxis tick={{ fill: "var(--muted)" }} />
            <Tooltip
              contentStyle={{
                background: "var(--surface)",
                color: "var(--ink)",
                borderColor: "var(--line)",
              }}
            />
            <Bar dataKey="value" fill="var(--leaf)" radius={[6, 6, 0, 0]} />
          </BarChart>
        </ResponsiveContainer>
      </div>
      <details>
        <summary>{title}</summary>
        <table>
          <tbody>
            {points.map((point) => (
              <tr key={point.label}>
                <th scope="row">{point.label}</th>
                <td>{point.value}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  );
}
