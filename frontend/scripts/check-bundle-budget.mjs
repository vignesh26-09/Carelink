import { readdirSync, readFileSync } from "node:fs";
import { gzipSync } from "node:zlib";
import path from "node:path";
import { fileURLToPath } from "node:url";

const distDir = fileURLToPath(new URL("../dist", import.meta.url));
const assetsDir = path.join(distDir, "assets");
const indexHtml = readFileSync(path.join(distDir, "index.html"), "utf8");

function gzipBytes(filePath) {
  return gzipSync(readFileSync(filePath)).length;
}

const kb = (bytes) => `${(bytes / 1024).toFixed(2)} KB`;

// Measure assets loaded eagerly on initial navigation (referenced from index.html).
const initialJsFiles = [
  ...indexHtml.matchAll(/<script[^>]+src="\/assets\/([^"]+\.js)"/g),
].map((match) => match[1]);
const initialCssFiles = [
  ...indexHtml.matchAll(/<link[^>]+href="\/assets\/([^"]+\.css)"/g),
].map((match) => match[1]);

const budgets = {
  initialJsGzipBytes: 200 * 1024,
  initialCssGzipBytes: 20 * 1024,
  maxRouteChunkGzipBytes: 120 * 1024,
  maxImageBytes: 200 * 1024,
};

// Optional desktop-only decorative ASCII art engine loaded asynchronously after idle.
const exemptChunks = /^(kit|field-worker)-/;

const initialJsGzip = initialJsFiles.reduce(
  (total, file) => total + gzipBytes(path.join(assetsDir, file)),
  0,
);
const initialCssGzip = initialCssFiles.reduce(
  (total, file) => total + gzipBytes(path.join(assetsDir, file)),
  0,
);

const failures = [];
console.log(
  `Initial JS (gzip):  ${kb(initialJsGzip)} / ${kb(budgets.initialJsGzipBytes)}`,
);
console.log(
  `Initial CSS (gzip): ${kb(initialCssGzip)} / ${kb(budgets.initialCssGzipBytes)}`,
);

if (initialJsGzip > budgets.initialJsGzipBytes) {
  failures.push(
    `Initial JS bundle ${kb(initialJsGzip)} exceeds budget ${kb(budgets.initialJsGzipBytes)}`,
  );
}
if (initialCssGzip > budgets.initialCssGzipBytes) {
  failures.push(
    `Initial CSS bundle ${kb(initialCssGzip)} exceeds budget ${kb(budgets.initialCssGzipBytes)}`,
  );
}

for (const file of readdirSync(assetsDir)) {
  const fullPath = path.join(assetsDir, file);
  if (file.endsWith(".js") && !initialJsFiles.includes(file) && !exemptChunks.test(file)) {
    const size = gzipBytes(fullPath);
    if (size > budgets.maxRouteChunkGzipBytes) {
      failures.push(
        `Lazy JS chunk ${file} (${kb(size)} gzip) exceeds budget ${kb(budgets.maxRouteChunkGzipBytes)}`,
      );
    }
  }
  if (/\.(avif|webp)$/i.test(file)) {
    const raw = readFileSync(fullPath).length;
    if (raw > budgets.maxImageBytes) {
      failures.push(
        `Modern image ${file} (${kb(raw)}) exceeds budget ${kb(budgets.maxImageBytes)}`,
      );
    }
  }
}

if (failures.length) {
  for (const failure of failures) console.error(`BUDGET FAIL: ${failure}`);
  process.exitCode = 1;
} else {
  console.log("All CareLink bundle and modern image budgets pass.");
}
