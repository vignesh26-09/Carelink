import { readFileSync } from "node:fs";
const css = readFileSync(
  new URL("../src/styles/tokens.css", import.meta.url),
  "utf8",
);
const tokens = (block) =>
  Object.fromEntries(
    [...block.matchAll(/--([\w-]+):\s*(#[\da-f]{6})\s*;/gi)].map((match) => [
      match[1],
      match[2],
    ]),
  );
const light = tokens(css.match(/:root\s*\{([^}]+)\}/)[1]);
const dark = {
  ...light,
  ...tokens(css.match(/:root\[data-theme=["']dark["']\]\s*\{([^}]+)\}/)[1]),
};
function luminance(hex) {
  const channels = hex
    .slice(1)
    .match(/../g)
    .map((channel) => parseInt(channel, 16) / 255)
    .map((channel) =>
      channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4,
    );
  return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722;
}
const pairs = [
  ...["page", "surface", "surface-raised", "surface-subtle"].flatMap(
    (surface) => [
      ["ink", surface],
      ["muted", surface],
      ["leaf", surface],
    ],
  ),
  ["on-primary", "primary"],
  ["on-primary", "primary-hover"],
  ["on-accent", "accent"],
  ...["success", "warning", "danger", "info"].map((tone) => [
    `${tone}-fg`,
    `${tone}-bg`,
  ]),
];
let failed = false;
for (const [theme, palette] of Object.entries({ light, dark }))
  for (const [foreground, background] of pairs) {
    const values = [
      luminance(palette[foreground]),
      luminance(palette[background]),
    ].sort((a, b) => b - a);
    const contrast = (values[0] + 0.05) / (values[1] + 0.05);
    if (contrast < 4.5) {
      console.error(
        `${theme}: ${foreground} on ${background}: ${contrast.toFixed(2)} (requires 4.5)`,
      );
      failed = true;
    }
  }
if (failed) process.exitCode = 1;
else
  console.log(
    `${pairs.length * 2} light and dark text contrast pairs pass WCAG AA.`,
  );
