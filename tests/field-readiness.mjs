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
assert.ok(source.includes("localStorage.getItem(KEY) !== serialized"), "saved data must be read back before success");
assert.ok(source.includes("KEY + \".recovery\""), "damaged source data must be retained separately before replacement");
assert.ok(source.includes("if (corruptStoredData && !allowReplace)"), "damaged data must block ordinary writes");
assert.ok(source.includes("window.addEventListener"), "cross-tab changes must be detected");
assert.ok(source.includes("if (externalConflict)"), "stale tabs must be prevented from saving");
assert.ok(source.includes("navigator.storage.persist()"), "planner must request browser persistent storage where supported");
assert.ok(source.includes("navigator.storage.estimate()"), "planner must inspect browser storage usage where supported");
assert.ok(source.includes("const ids = new Set()"), "imports must reject duplicate custom item IDs");
assert.ok(source.includes("typeof value.checked[key] === \"boolean\""), "imported check states must be booleans");
assert.ok(source.includes("setTimeout(() => URL.revokeObjectURL(url), 1500)"), "download URL must not be revoked immediately");
assert.ok(source.includes("if (!save(true))"), "confirmed replacement must handle persistence failure");

class FakeElement {
  constructor(tag) {
    this.tagName = tag;
    this.children = [];
    this.listeners = {};
    this.dataset = {};
    this.attributes = {};
    this.value = "";
    this.files = [];
    this.disabled = false;
    this.hidden = false;
    this.checked = false;
    this.textContent = "";
    this.className = "";
  }
  append(...nodes) { this.children.push(...nodes); }
  appendChild(node) { this.children.push(node); return node; }
  replaceChildren(...nodes) { this.children = [...nodes]; }
  addEventListener(type, callback) { this.listeners[type] = callback; }
  setAttribute(name, value) { this.attributes[name] = value; }
  click() { if (this.disabled) return; if (this.listeners.click) return this.listeners.click(); }
  remove() { this.removed = true; }
  querySelector(selector) {
    const wanted = selector.startsWith(".") ? selector.slice(1) : selector;
    const visit = node => {
      if ((node.className || "").split(/\s+/).includes(wanted)) return node;
      for (const child of node.children || []) { const found = visit(child); if (found) return found; }
      return null;
    };
    return visit(this);
  }
}
function makeStorage(seed = {}) {
  const values = new Map(Object.entries(seed));
  let failWrites = false;
  return {
    getItem(key) { return values.has(key) ? values.get(key) : null; },
    setItem(key, value) { if (failWrites) throw new Error("quota exceeded"); values.set(key, String(value)); },
    removeItem(key) { values.delete(key); },
    setFail(value) { failWrites = value; },
    raw(key) { return values.get(key) ?? null; }
  };
}
function boot(seed = {}) {
  const storage = makeStorage(seed);
  const host = new FakeElement("div");
  const all = [];
  const document = {
    body: new FakeElement("body"),
    getElementById(id) { return id === "fieldReadiness" ? host : null; },
    createElement(tag) { const node = new FakeElement(tag); all.push(node); return node; }
  };
  let confirmAnswer = true;
  let revoked = false;
  let scheduled = null;
  const url = {
    createObjectURL() { return "blob:test-backup"; },
    revokeObjectURL() { revoked = true; }
  };
  const windowListeners = {};
  const window = {
    confirm() { return confirmAnswer; },
    setTimeout(callback) { scheduled = callback; return 1; },
    addEventListener(type, callback) { windowListeners[type] = callback; }
  };
  vm.runInNewContext(source, {
    document, window, localStorage: storage, URL: url,
    Blob: class Blob { constructor(parts, options) { this.parts = parts; this.type = options.type; } },
    Date, Math, JSON, Object, Array, String, Error
  }, { filename: "field-readiness.js" });
  const find = (tag, predicate = () => true) => all.find(node => node.tagName === tag && predicate(node));
  const status = () => host.children[1];
  const groups = () => host.children[3];
  const addRow = () => host.querySelector(".readiness-add");
  const actions = () => host.children[7];
  return { storage, host, all, find, status, groups, addRow, actions, window,
    setConfirm(value) { confirmAnswer = value; },
    get revoked() { return revoked; },
    runScheduled() { if (scheduled) scheduled(); },
    dispatchStorage(event) { if (windowListeners.storage) windowListeners.storage(event); }
  };
}

// Normal persistence and custom item creation.
{
  const app = boot();
  const firstCheckbox = app.groups().children[0].children[1].children[0];
  firstCheckbox.checked = true;
  firstCheckbox.listeners.change();
  const stored = JSON.parse(app.storage.raw("harcom_field_readiness_v1"));
  assert.equal(stored.checked["before:0"], true, "check changes must persist");
  const customInput = app.addRow().children[0];
  const addButton = app.addRow().children[1];
  customInput.value = "Check spare batteries";
  addButton.click();
  const updated = JSON.parse(app.storage.raw("harcom_field_readiness_v1"));
  assert.equal(updated.custom.length, 1, "custom check must persist");
  assert.equal(updated.custom[0].label, "Check spare batteries");
}

// A quota failure must not leave the UI claiming an unsaved check is complete.
{
  const app = boot();
  app.storage.setFail(true);
  const firstCheckbox = app.groups().children[0].children[1].children[0];
  firstCheckbox.checked = true;
  firstCheckbox.listeners.change();
  assert.equal(firstCheckbox.checked, false, "failed save must revert the visible checkbox");
  assert.match(app.status().textContent, /Could not save|quota exceeded/, "failed save must be visible");
}

// Corrupt data must be locked and preserved before an explicitly confirmed reset.
{
  const damaged = "{not-valid-json";
  const app = boot({ harcom_field_readiness_v1: damaged });
  assert.equal(app.addRow().children[1].disabled, true, "ordinary edits must be locked while saved data is damaged");
  const checkbox = app.groups().children[0].children[1].children[0];
  assert.equal(checkbox.disabled, true, "saved checks must be locked while damaged data is present");
  const reset = app.actions().children[2];
  reset.click();
  assert.equal(app.storage.raw("harcom_field_readiness_v1.recovery"), damaged, "original damaged bytes must be preserved");
  const recovered = JSON.parse(app.storage.raw("harcom_field_readiness_v1"));
  assert.equal(recovered.custom.length, 0, "confirmed reset must write a valid empty state");
  assert.match(app.status().textContent, /Saved separately|Saved on this device/, "successful recovery reset must report saved state");
}

// A second tab changing the planner must lock stale edits instead of overwriting newer data.
{
  const app = boot();
  app.dispatchStorage({ key: "harcom_field_readiness_v1", oldValue: "old", newValue: "new" });
  assert.equal(app.addRow().children[1].disabled, true, "stale tab must disable custom edits");
  const checkbox = app.groups().children[0].children[1].children[0];
  assert.equal(checkbox.disabled, true, "stale tab must disable checklist edits");
  assert.match(app.status().textContent, /Another app window changed/, "stale tab must explain the conflict");
}

// A browser-wide localStorage.clear() event must also lock a stale planner window.
{
  const app = boot();
  app.dispatchStorage({ key: null, oldValue: null, newValue: null });
  assert.equal(app.addRow().children[1].disabled, true, "storage clear must lock stale custom edits");
  const checkbox = app.groups().children[0].children[1].children[0];
  assert.equal(checkbox.disabled, true, "storage clear must lock stale checklist edits");
  assert.match(app.status().textContent, /Another app window changed/, "storage clear must explain the conflict");
}

// Valid imports replace the planner state only after confirmation; invalid imports leave it untouched.
{
  const app = boot();
  const fileInput = app.actions().children[3];
  const payload = {
    format: "HARCOM_FIELD_READINESS_BACKUP",
    version: 1,
    exportedAt: new Date().toISOString(),
    data: { checked: { "before:0": true }, custom: [{ id: "battery-check", label: "Check spare batteries", done: false }], savedAt: null }
  };
  const raw = JSON.stringify(payload);
  fileInput.files = [{ size: raw.length, text: async () => raw }];
  await fileInput.listeners.change();
  const imported = JSON.parse(app.storage.raw("harcom_field_readiness_v1"));
  assert.equal(imported.checked["before:0"], true, "valid import must restore checked state");
  assert.equal(imported.custom[0].label, "Check spare batteries", "valid import must restore custom checks");

  const beforeInvalid = app.storage.raw("harcom_field_readiness_v1");
  const invalid = { ...payload, data: { checked: {}, custom: [
    { id: "duplicate", label: "First", done: false },
    { id: "duplicate", label: "Second", done: false }
  ], savedAt: null } };
  const invalidRaw = JSON.stringify(invalid);
  fileInput.files = [{ size: invalidRaw.length, text: async () => invalidRaw }];
  await fileInput.listeners.change();
  assert.equal(app.storage.raw("harcom_field_readiness_v1"), beforeInvalid, "invalid import must not alter saved data");
}

// Export must request a download and defer object-URL cleanup.
{
  const app = boot();
  app.actions().children[0].click();
  assert.match(app.status().textContent, /download requested/, "export must not claim the file was saved before user verification");
  assert.equal(app.revoked, false, "download URL must remain alive briefly for the browser download");
  app.runScheduled();
  assert.equal(app.revoked, true, "download URL should be revoked after the grace period");
}

console.log("Field readiness runtime checks: PASS (normal save, custom checks, quota rollback, corrupt-data recovery, stale-tab locking, storage-clear conflict, import validation, export lifecycle).");
