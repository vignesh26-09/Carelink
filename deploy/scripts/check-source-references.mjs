import { readdirSync, readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import path from "node:path";

function javaFiles(dir) {
  return readdirSync(dir, { withFileTypes: true }).flatMap(entry => {
    const file = path.join(dir, entry.name);
    return entry.isDirectory() ? javaFiles(file) : file.endsWith(".java") ? [file] : [];
  });
}
const root = fileURLToPath(new URL("../../", import.meta.url));
const main = javaFiles(path.join(root, "backend", "src", "main", "java"));
const all = [...main, ...javaFiles(path.join(root, "backend", "src", "test", "java"))];
const text = new Map(all.map(file => [file, readFileSync(file, "utf8")]));
const managed = /@(Configuration|Component|Service|Repository|Entity|Controller|RestController|SpringBootApplication|RestControllerAdvice)\b/;
const unreferenced = main.filter(file => {
  const name = path.basename(file, ".java");
  if (managed.test(text.get(file))) return false;
  const pattern = new RegExp(`\\b${name}\\b`);
  return !all.some(other => other !== file && pattern.test(text.get(other)));
});
for (const file of unreferenced) console.log(path.relative(root, file));
console.log(`${unreferenced.length} unreferenced Java source candidates (excluding framework-discovered classes).`);
if (unreferenced.length) process.exitCode = 1;
