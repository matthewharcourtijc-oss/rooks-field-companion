import fs from "node:fs";
import vm from "node:vm";
import assert from "node:assert/strict";

const html = fs.readFileSync("index.html", "utf8");
const worker = fs.readFileSync("service-worker.js", "utf8");
const manifest = JSON.parse(fs.readFileSync("manifest.json", "utf8"));
const readme = fs.readFileSync("README.md", "utf8");
const fieldRecords = fs.readFileSync("field-records.js", "utf8");
const fieldRecordsUI = fs.readFileSync("field-records-ui.js", "utf8");
const deploymentWorkflow = fs.readFileSync(".github/workflows/static.yml", "utf8");

// Release-safety regression: both hosted workflows are fully disabled.
// No trigger, reusable entry point, deployment job or write permission may
// be present until the owner explicitly approves a budgeted release run.
assert.match(deploymentWorkflow, /^on:\s*\[\]\s*$/m,
  "Pages workflow must have no trigger");
assert.doesNotMatch(deploymentWorkflow, /^\s*(push|pull_request|workflow_dispatch|workflow_call):/m,
  "Pages workflow must not expose automatic, manual or reusable triggers");
assert.doesNotMatch(deploymentWorkflow, /^\s*deploy:/m,
  "disabled Pages workflow must not contain a deployment job");
assert.doesNotMatch(deploymentWorkflow, /pages:\s*write|id-token:\s*write/,
  "disabled Pages workflow must not retain deployment permissions");
assert.match(deploymentWorkflow, /permissions:\n  contents: read/,
  "disabled Pages workflow must retain read-only permissions");
const androidWorkflow = fs.readFileSync(".github/workflows/android-twa.yml", "utf8");
const nightlyWorkflow = fs.readFileSync(".github/workflows/nightly-regression.yml", "utf8");
assert.match(androidWorkflow, /^on:\s*\[\]\s*$/m,
  "Android workflow must have no trigger");
assert.doesNotMatch(androidWorkflow, /^\s*(push|pull_request|workflow_dispatch|workflow_call):/m,
  "Android workflow must not expose automatic, manual or reusable triggers");
assert.doesNotMatch(androidWorkflow, /contents:\s*write|packages:\s*write/,
  "disabled Android workflow must not retain write permissions");
assert.match(nightlyWorkflow, /^on:\s*\[\]\s*$/m,
  "nightly regression workflow must have no trigger");
assert.doesNotMatch(nightlyWorkflow, /^\s*(push|pull_request|workflow_dispatch|workflow_call):/m,
  "nightly regression workflow must not expose triggers");

assert.ok(html.includes("Field Companion | HARCOM Industries"), "app title/brand mismatch");
assert.match(html, /data-release="0\.9\.10"/, "HTML release metadata must match the v0.9.10 app release");
assert.match(worker, /harcom-field-companion-v0.9.23/, "service-worker cache revision must be v0.9.23");
assert.ok(html.includes('id="fieldRecords"'), "field records mount point missing");
assert.ok(html.includes('data-tab="fieldRecordsPanel"'), "field records tab missing");
assert.ok(html.includes('src="./field-records.js"'), "field records database module missing");
assert.ok(html.includes('src="./field-records-ui.js"'), "field records interface module missing");
assert.ok(worker.includes('"./field-records.js"') && worker.includes('"./field-records-ui.js"'), "field records modules must be precached");
assert.ok(readme.includes("v0.9.5 — HARCOM Ownership & Provenance"), "README ownership history missing");
assert.ok(readme.includes("v0.9.9 — Dangerous fungi & berries guide"), "README dangerous-species release note missing");
assert.ok(html.includes('id="toxic-plants"'), "dangerous fungi and berries section missing");
assert.ok(html.includes("14 illustrated species cards"), "species guide card count notice missing");
assert.ok(html.includes("DO NOT EAT ANY WILD MUSHROOM OR BERRY"), "species safety disclaimer missing");
assert.ok(html.includes("Do not induce vomiting"), "poisoning response must prohibit induced vomiting");
assert.ok(html.includes("NHS — Poisoning and emergency advice"), "NHS poisoning reference missing");
assert.equal((html.match(/class="species-card"/g)||[]).length,14,"expected 14 dangerous species illustrated cards");
assert.equal((html.match(/class="species-plate"/g)||[]).length,14,"every species card must have an offline illustration");
assert.ok(html.includes('id="harcom-identity-v094"'), "HARCOM visual identity layer missing");
assert.ok(html.includes("<h1>FIELD COMPANION</h1>"), "clean product title missing");
assert.ok(readme.includes("fully offline manual search"), "README missing manual search feature");
assert.ok(manifest.name.includes("HARCOM Industries"), "manifest brand name is stale");
assert.equal(manifest.id, "./", "manifest must declare a stable install identity");
assert.equal(manifest.prefer_related_applications, false, "manifest must prefer the web app, not an external store");
assert.ok(html.includes("FIELD MANUAL"), "manual brand footer missing");
assert.ok(html.includes("INDEPENDENCE THROUGH KNOWLEDGE • OFFLINE READY"), "consumer-facing product descriptor missing");
assert.ok(html.includes("HARCOM INDUSTRIES"), "prominent consumer brand missing");
assert.ok(html.includes('data-owner="HARCOM Industries"'), "machine-readable owner identity missing");
assert.ok(html.includes('name="author" content="HARCOM Industries"'), "author metadata missing");
assert.ok(html.includes("© 2026 HARCOM INDUSTRIES. ALL RIGHTS RESERVED."), "visible ownership notice missing");
assert.ok(html.includes('id="harcom-ownership-v095"'), "ownership styling missing");
assert.ok(manifest.name.includes("HARCOM Industries"), "install identity missing");
assert.equal(manifest.short_name, "HARCOM Field");
assert.ok(readme.includes("Ownership and permissions"), "README ownership section missing");
assert.ok(html.includes("FIELD READY"), "consumer-facing field-ready label missing");
assert.ok(html.includes("DEVICE DATA NOTICE"), "consumer-facing local-data privacy notice missing");
assert.ok(html.includes("Field Companion does not encrypt your records"), "unencrypted local storage warning missing");
assert.ok(html.includes("Clearing this site’s data can permanently erase records"), "site-data loss warning missing");
assert.ok(html.includes("AES-256-GCM"), "encrypted backup must use AES-256-GCM");
assert.ok(html.includes("PBKDF2-SHA-256"), "encrypted backup must derive keys with PBKDF2-SHA-256");
assert.ok(html.includes("BACKUP_KDF_ITERATIONS=310000"), "encrypted backup KDF work factor missing");
assert.ok(html.includes("async function readBackupText"), "encrypted and standard backup parser missing");
assert.ok(html.includes("Decryption failed. Check the password or backup file; current records are unchanged."), "failed decryption must preserve existing records");
assert.ok(html.includes("id=\"exportEncryptedBtn\""), "encrypted backup export control missing");
assert.ok(html.includes("id=\"backupPassword\""), "encrypted backup password control missing");
assert.match(html, /textContent\s*=\s*item\.text/, "task content must be rendered as text, not executable markup");
assert.match(html, /textContent\s*=\s*n\.text/, "note content must be rendered as text, not executable markup");
assert.match(html, /textContent\s*=\s*`\[\$\{time\}\] \$\{l\.text\}`/, "log content must be rendered as text, not executable markup");
assert.doesNotMatch(html, /innerHTML\s*=\s*`[^`]*\$\{(?:item|n|l)\./, "untrusted record data must never be interpolated into HTML");
assert.ok(!html.includes("single atomic key harcom_data"), "developer storage diagnostics leaked into consumer counts");
assert.ok(!html.includes("Backup manually verified:"), "developer-style backup status leaked into consumer UI");
assert.ok(html.includes('<link rel="manifest" href="./manifest.json">'), "manifest link must resolve to shipped manifest.json");

assert.ok(html.includes('id="knowledgeSearch"'), "offline knowledge search control missing");
assert.ok(html.includes('id="knowledgeCategories"'), "knowledge category browser missing");
assert.ok(html.includes('id="knowledgeArticleContent"'), "knowledge article reader missing");
assert.ok(html.includes('data-knowledge-article="suspected-poisoning"'), "emergency quick reference missing");
assert.ok(html.includes('src="./knowledge/ui.js"'), "knowledge UI module missing");
assert.ok(html.includes('src="./knowledge/engine.js"'), "knowledge database module missing");
assert.ok(html.includes('src="./knowledge/updater.js"'), "knowledge updater module missing");
assert.ok(html.includes('src="./knowledge/crypto.js"'), "knowledge signature verifier module missing");
assert.ok(worker.includes('"./knowledge/content/uk-core-v1.json"'), "starter knowledge pack must be precached for offline first use");
assert.ok(worker.includes('"./knowledge/ui.js"'), "knowledge UI must be precached");
assert.ok(worker.includes('url.pathname.endsWith("/knowledge/release.json")'), "update manifest must bypass cache-first handling");
assert.ok(html.includes('id="manualSearch"'), "offline manual search control missing");
assert.ok(html.includes("Offline field-manual search: local index"), "manual search must remain local/offline");
assert.ok(html.includes("BUILD A SIMPLE GRAVITY PRE-FILTER"), "water filter build guide missing");
assert.ok(html.includes("COMMERCIAL TOURNIQUET — LIMB PLACEMENT"), "tourniquet visual missing");
assert.ok(html.includes("all-topic offline cross-navigation"), "cross-topic navigation missing");
assert.ok(html.includes("THE RESPONSE LOOP"), "field response visual missing");
assert.match(html, /addEventListener\('input',update\)/, "manual search input handler missing");
assert.ok(html.includes('id="manualSearchCount"'), "manual search result status missing");

const requiredIds = [
  "readiness", "tasks", "notes", "log", "guide", "backup",
  "priorities", "fieldcraft", "trauma", "remote-care", "firstaid",
  "shelter", "fire", "water", "sanitation", "food", "fungi", "toxic-plants",
  "navigation", "weather", "rescue", "kit",
  "campcraft", "knots", "firecraft", "watercraft",
  "navigation-practice", "field-tools", "camp-systems", "signalling"
];
const ids = [...html.matchAll(/\bid=["']([^"']+)["']/g)].map(match => match[1]);
const idSet = new Set(ids);
assert.ok(idSet.has("library"), "offline knowledge library panel missing");
assert.ok(html.includes('id="fieldReadiness"'), "readiness planner mount point missing");
assert.ok(html.includes('src="./field-readiness.js"'), "readiness planner script missing");
assert.ok(worker.includes('"./field-readiness.js"'), "readiness planner must be precached");
for (const id of requiredIds) {
  assert.ok(idSet.has(id), "missing required panel or manual section: " + id);
}
assert.equal(ids.length, idSet.size, "duplicate HTML id detected");

const links = [...html.matchAll(/href=["']#([^"']+)["']/g)].map(match => match[1]);
for (const target of links) {
  assert.ok(idSet.has(target), "broken in-page link: #" + target);
}
for (const id of requiredIds.slice(6)) {
  assert.ok(html.includes('<a href="#' + id + '">'), "manual table of contents missing: #" + id);
}

const diagrams = [...html.matchAll(/<svg\b/g)];
assert.ok(diagrams.length >= 18, "expected at least 18 embedded SVG diagrams; found " + diagrams.length);
assert.ok(!/<img[^>]+src=["']https?:/i.test(html), "remote images break full offline manual");
assert.doesNotMatch(html, /<script[^>]+src=["']https?:/i, "remote scripts break offline-first operation");
assert.doesNotMatch(html, /fonts\.googleapis\.com/i, "hosted fonts break offline-first operation");

const scripts = [...html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/g)];
assert.ok(scripts.length >= 2, "expected embedded application scripts");
scripts.forEach((match, index) => new vm.Script(match[1], { filename: "index-inline-" + index + ".js" }));
new vm.Script(worker, { filename: "service-worker.js" });
new vm.Script(fieldRecords, { filename: "field-records.js" });
new vm.Script(fieldRecordsUI, { filename: "field-records-ui.js" });
assert.ok(html.includes('src="./field-records.js"'), "field records database module must load");
assert.ok(html.includes('src="./field-records-ui.js"'), "field records UI module must load");
assert.ok(worker.includes('"./field-records.js"') && worker.includes('"./field-records-ui.js"'), "field records modules must be offline precached");

assert.equal(manifest.start_url, "./");
assert.equal(manifest.scope, "./");
assert.ok(manifest.name.includes("Field Companion"));
assert.ok(fs.existsSync("icon.svg"), "manifest icon file is missing");
const icon = fs.readFileSync("icon.svg", "utf8");
assert.ok(icon.includes("viewBox=\"0 0 512 512\"") && icon.includes("#FF7518") && icon.includes("#000000") && icon.includes("Viking-head"), "official HARCOM Viking-head icon palette or dimensions missing");
assert.ok(html.includes('<link rel="icon" type="image/svg+xml" href="./icon.svg">'), "browser favicon missing");
assert.ok(manifest.icons.some(item => item.src === "./icon.svg" && item.type === "image/svg+xml"), "installed app icon missing");

for (const icon of [
  {path:"icon-192.png", size:192},
  {path:"icon-512.png", size:512}
]) {
  assert.ok(fs.existsSync(icon.path), icon.path + " is missing");
  const png = fs.readFileSync(icon.path);
  assert.equal(png.subarray(0,8).toString("hex"), "89504e470d0a1a0a", icon.path + " is not a PNG");
  assert.equal(png.readUInt32BE(16), icon.size, icon.path + " has the wrong width");
  assert.equal(png.readUInt32BE(20), icon.size, icon.path + " has the wrong height");
  assert.ok(manifest.icons.some(item => item.src === "./" + icon.path && item.type === "image/png" && item.sizes === icon.size + "x" + icon.size), icon.path + " is missing from the manifest");
  assert.ok(worker.includes('"./' + icon.path + '"'), icon.path + " is not precached");
}
assert.match(html, /serviceWorker\.register/);
assert.match(worker, /await cache\.addAll/);
assert.equal(manifest.display, "standalone", "installed Field Companion must retain its standalone app display mode");
const shellMatch = worker.match(/const APP_SHELL = \[([\s\S]*?)\]/);
assert.ok(shellMatch, "service-worker offline app shell list missing");
const shellPaths = [...shellMatch[1].matchAll(/["'](\.\/[^"']+)["']/g)].map(match => match[1]);
assert.ok(shellPaths.length > 0, "service-worker offline app shell must not be empty");
for (const path of shellPaths) {
  assert.ok(fs.existsSync(path), "offline app shell asset is missing: " + path);
}
assert.match(worker, /await cache\.put/);
assert.doesNotMatch(worker, /self\.skipWaiting\s*\(/, "updates must not force takeover of an open app session");
assert.match(worker, /if \(previousCaches\.length === 0\) await self\.clients\.claim\(\)/, "first install must claim the initial page so offline use works immediately");


// Exercise offline search behaviour with a small DOM test double.
const searchInput = {
  value: "",
  listeners: {},
  blurred: false,
  addEventListener(type, callback) { this.listeners[type] = callback; },
  blur() { this.blurred = true; }
};
const searchCount = { textContent: "" };
const searchResults = { children: [], hidden: true, replaceChildren() { this.children = []; }, appendChild(node) { this.children.push(node); } };
const searchClear = { addEventListener(type, callback) { this[type] = callback; } };
const created = [];
const searchSections = [
  { id: "water", textContent: "Water purification and safe storage", hidden: false, querySelector() { return { textContent: "Water purification" }; }, scrollIntoView() {} },
  { id: "shelter", textContent: "Shelter site selection and insulation", hidden: false, querySelector() { return { textContent: "Shelter" }; }, scrollIntoView() {} }
];
const searchLinks = [
  { getAttribute() { return "#water"; }, hidden: false },
  { getAttribute() { return "#shelter"; }, hidden: false }
];
const searchManual = {
  querySelectorAll(selector) {
    if (selector === "section[id]") return searchSections;
    if (selector === '.toc a[href^="#"]') return searchLinks;
    return [];
  }
};
const searchDocument = {
  getElementById(id) {
    if (id === "manualSearch") return searchInput;
    if (id === "manualSearchCount") return searchCount;
    if (id === "manualSearchResults") return searchResults;
    if (id === "clearManualSearch") return searchClear;
    return null;
  },
  querySelector(selector) {
    return selector === "#guide .manual-content" ? searchManual : null;
  },
  createElement(tag) { const node = { tag, children: [], append(...items) { this.children.push(...items); }, addEventListener(type, callback) { this[type] = callback; } }; created.push(node); return node; }
};
const searchScript = scripts.find(match => match[1].includes("Offline field-manual search: local index"));
assert.ok(searchScript, "offline manual search script missing");
vm.runInNewContext(searchScript[1], { document: searchDocument, history: { replaceState() {} }, setTimeout() {} });
assert.equal(searchCount.textContent, "Search 2 field topics", "search initial topic count incorrect");
searchInput.value = "water";
searchInput.listeners.input();
assert.equal(searchSections[0].hidden, false, "matching section was hidden");
assert.equal(searchSections[1].hidden, true, "non-matching section remained visible");
assert.equal(searchLinks[0].hidden, false, "matching TOC link was hidden");
assert.equal(searchLinks[1].hidden, true, "non-matching TOC link remained visible");
assert.equal(searchCount.textContent, "1 matching topic", "matching result count incorrect");
assert.equal(searchResults.children.length, 1, "matching search result not rendered");
searchInput.value = "no-such-topic";
searchInput.listeners.input();
assert.equal(searchCount.textContent, "0 matching topics", "zero-result count incorrect");
searchInput.listeners.keydown({ key: "Escape" });
assert.equal(searchInput.value, "", "Escape did not clear the search");
assert.equal(searchSections.every(section => !section.hidden), true, "Escape did not restore all sections");
assert.equal(searchInput.blurred, true, "Escape did not return focus from search");
assert.equal(searchCount.textContent, "Search 2 field topics", "Escape did not reset search count");


/* Exercise the Android install prompt and installed-state UI without a real browser. */
const installScript = scripts.find(match => match[1].includes("Android PWA install guidance"));
assert.ok(installScript, "Android install-flow script missing");
assert.ok(html.includes('id="installPanel"'), "Android install panel missing");
assert.ok(html.includes('aria-controls="installSteps"'), "install help control must be associated with its instructions");
assert.ok(html.includes('id="openChromeBtn"'), "Android install panel must offer a direct Chrome hand-off");
assert.ok(html.includes('package=com.android.chrome'), "Chrome hand-off must target Android Chrome");
assert.ok(html.includes("intent://www.google.com/#Intent;scheme=https;package=com.android.chrome;"), "Chrome hand-off must launch outside the installed PWA scope");
assert.ok(!html.includes("intent://matthewharcourtijc-oss.github.io/rooks-field-companion/#Intent"), "Chrome hand-off must not relaunch the installed PWA URL");
assert.ok(html.includes("paste the Field Companion address into Chrome’s address bar"), "Chrome hand-off must explain the address-bar step");
assert.ok(html.includes("If it is already installed, that menu option may not appear"), "install guidance must explain why Chrome may hide the install menu for an installed PWA");
assert.ok(html.includes("Add to Home screen"), "manual Android installation fallback missing");
const installElements = new Map();
for (const id of ["installPanel","installAppBtn","installStepsBtn","installSteps","installState"]) {
  installElements.set(id, {
    id, hidden: id === "installPanel" || id === "installSteps" || id === "installAppBtn",
    disabled: false, textContent: "", listeners: {}, attributes: {},
    addEventListener(type, callback) { this.listeners[type] = callback; },
    setAttribute(name, value) { this.attributes[name] = value; },
    focus() { this.focused = true; }
  });
}
const installWindowEvents = {};
const installWindow = {
  navigator: { standalone: false },
  matchMedia() { return { matches: false }; },
  addEventListener(type, callback) { installWindowEvents[type] = callback; }
};
const installDocument = { getElementById(id) { return installElements.get(id) || null; } };
vm.runInNewContext(installScript[1], {
  document: installDocument,
  window: installWindow,
  navigator: { userAgent: "Mozilla/5.0 (Linux; Android 15) Chrome/130.0 Mobile" },
  location: { protocol: "https:", hostname: "example.test" }
});
const installPanel = installElements.get("installPanel");
const installButton = installElements.get("installAppBtn");
const installStepsButton = installElements.get("installStepsBtn");
const installSteps = installElements.get("installSteps");
const installState = installElements.get("installState");
assert.equal(installPanel.hidden, false, "Android install panel should be visible on secure Android origins");
assert.equal(installButton.hidden, true, "install control must stay hidden until the browser offers an install API or prompt");
let promptCalled = false;
const promptEvent = {
  prevented: false,
  preventDefault() { this.prevented = true; },
  prompt() { promptCalled = true; return Promise.resolve(); },
  userChoice: Promise.resolve({ outcome: "accepted" })
};
installWindowEvents.beforeinstallprompt(promptEvent);
assert.equal(promptEvent.prevented, true, "browser install prompt must be deferred until the user taps");
assert.equal(installState.textContent, "Ready to install on this Android device.");
await installButton.listeners.click();
assert.equal(promptCalled, true, "install button must invoke the browser prompt");
assert.match(installState.textContent, /Installation accepted/, "accepted install choice should be reported");
installWindowEvents.appinstalled();
assert.equal(installButton.disabled, true, "installed state must prevent repeat install attempts");
assert.equal(installButton.textContent, "APP INSTALLED");
assert.equal(installSteps.hidden, true, "installed state should close installation instructions");
assert.equal(installStepsButton.hidden, true, "installed state should hide redundant installation help");

// The modern Web Install API is used when the browser exposes it; it still runs
// directly inside the user's click and the browser retains installation consent.
const nativeInstallElements = new Map();
for (const id of ["installPanel","installAppBtn","installStepsBtn","installSteps","installState"]) {
  nativeInstallElements.set(id, {
    id, hidden: id === "installPanel" || id === "installSteps" || id === "installAppBtn",
    disabled: false, textContent: "", listeners: {}, attributes: {},
    addEventListener(type, callback) { this.listeners[type] = callback; },
    setAttribute(name, value) { this.attributes[name] = value; },
    focus() { this.focused = true; }
  });
}
let nativeInstallCalls = 0;
const nativeNavigator = {
  userAgent: "Mozilla/5.0 (Linux; Android 16) Chrome/140.0 Mobile",
  install: async () => { nativeInstallCalls++; }
};
const nativeWindow = {
  navigator: nativeNavigator,
  matchMedia() { return { matches: false }; },
  addEventListener(type, callback) { installWindowEvents["native:" + type] = callback; }
};
const nativeDocument = { getElementById(id) { return nativeInstallElements.get(id) || null; } };
vm.runInNewContext(installScript[1], {
  document: nativeDocument,
  window: nativeWindow,
  navigator: nativeNavigator,
  location: { protocol: "https:", hostname: "example.test" }
});
const nativeInstallButton = nativeInstallElements.get("installAppBtn");
const nativeInstallState = nativeInstallElements.get("installState");
assert.equal(nativeInstallButton.hidden, false, "modern install API should reveal the install control");
await nativeInstallButton.listeners.click();
assert.equal(nativeInstallCalls, 1, "modern navigator.install API should be called from the user click");
assert.equal(nativeInstallButton.hidden, true, "successful modern installation should hide the install control");
assert.match(nativeInstallState.textContent, /Installation completed or an existing app was opened/, "modern installation outcome should be reported accurately");

console.log("HARCOM Field Companion v0.9.9 validation passed: " + ids.length + " unique IDs, " + links.length + " valid in-page links, " + diagrams.length + " inline diagrams.");
