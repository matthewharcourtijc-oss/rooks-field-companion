import fs from "node:fs";
import vm from "node:vm";
import assert from "node:assert/strict";

const source = fs.readFileSync("field-readiness.js", "utf8");
new vm.Script(source, { filename: "field-readiness.js" });
assert.ok(source.includes('"harcom_field_readiness_v1"'), "planner must use a dedicated storage key");
assert.ok(!/rooks_tasks|rooks_notes|rooks_logs|harcom_data/.test(source), "planner must not access personal task/note/log stores");
assert.ok(source.includes("HARCOM_FIELD_READINESS_BACKUP"), "planner must support portable backup");
assert.ok(source.includes("MAX_ITEMS = 120") && source.includes("MAX_LABEL = 160"), "custom input must be bounded");
assert.ok(source.includes("textContent = text") && !source.includes("innerHTML"), "user text must be rendered as text, never HTML");
assert.ok(source.includes("file.size > 128 * 1024"), "imports must have a strict size limit");
assert.ok(source.includes("window.confirm"), "destructive import/reset must require confirmation");
assert.ok(source.includes("replaceChildren"), "rendering must replace content safely");
console.log("Field readiness static checks: PASS");
