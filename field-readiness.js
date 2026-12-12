/* HARCOM Field Companion — local field-readiness planner.
 * Uses its own small localStorage key; never reads or changes Tasks, Notes or Logs.
 * All user-entered text is rendered with textContent.
 */
(function () {
  "use strict";
  const KEY = "harcom_field_readiness_v1";
  const MAX_ITEMS = 120;
  const MAX_LABEL = 160;
  const host = document.getElementById("fieldReadiness");
  if (!host) return;

  const templates = [
    { id: "before", title: "Before departure", items: [
      "Check route, distance, terrain and daylight",
      "Check the latest weather and relevant warnings",
      "Tell someone the route and expected return",
      "Agree a check-in and overdue-action plan",
      "Check access, permissions and local restrictions"
    ]},
    { id: "clothing", title: "Clothing and shelter", items: [
      "Weather-appropriate layers and spare insulation",
      "Waterproof outer layer and dry spare clothing",
      "Suitable footwear and spare socks",
      "Emergency shelter or bivvy appropriate to the trip"
    ]},
    { id: "water-food", title: "Water and food", items: [
      "Enough drinking water for the route and conditions",
      "Suitable water-treatment method where needed",
      "Food and additional reserve for delays",
      "Food stored safely and waste packed out"
    ]},
    { id: "navigation", title: "Navigation and communication", items: [
      "Map and compass; route understood before setting off",
      "Phone charged; offline maps or route available",
      "Power bank and suitable charging cable",
      "Torch or headlamp with spare power"
    ]},
    { id: "safety", title: "Safety and first aid", items: [
      "First-aid kit suitable for the activity",
      "Know how to contact emergency services and share location",
      "Check-in contact knows when and how to raise concern",
      "Do not proceed if conditions or equipment exceed capability"
    ]}
  ];

  const state = { checked: {}, custom: [], savedAt: null };
  let storageAvailable = true;
  let corruptStoredData = false;
  let corruptRaw = null;
  let externalConflict = false;
  const el = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  };
  function validState(value) {
    if (!value || typeof value !== "object" || Array.isArray(value) ||
        !value.checked || typeof value.checked !== "object" || Array.isArray(value.checked) ||
        !Array.isArray(value.custom) || value.custom.length > MAX_ITEMS) return false;
    const checkKeys = Object.keys(value.checked);
    if (!checkKeys.every(key => /^(before|clothing|water-food|navigation|safety):\d+$/.test(key) &&
        typeof value.checked[key] === "boolean")) return false;
    const ids = new Set();
    return value.custom.every(item => {
      if (!item || typeof item.id !== "string" || !item.id || item.id.length > 80 ||
          ids.has(item.id) || typeof item.label !== "string" ||
          item.label.trim().length === 0 || item.label.length > MAX_LABEL ||
          typeof item.done !== "boolean") return false;
      ids.add(item.id);
      return true;
    });
  }
  function load() {
    try {
      const raw = localStorage.getItem(KEY);
      if (!raw) return;
      let parsed;
      try { parsed = JSON.parse(raw); } catch (_) {
        corruptStoredData = true;
        corruptRaw = raw;
        throw new Error("Saved readiness data is not valid JSON.");
      }
      if (!validState(parsed)) {
        corruptStoredData = true;
        corruptRaw = raw;
        throw new Error("Saved readiness data does not match the expected format.");
      }
      Object.assign(state, parsed);
    } catch (error) {
      storageAvailable = false;
      status.textContent = corruptStoredData
        ? "Saved checklist data is damaged. Changes are locked to protect it. Import a known-good backup or use confirmed reset; the original will be retained as a recovery copy."
        : "Local saving is unavailable. Export a backup if the checklist is still visible.";
      status.dataset.state = "warning";
    }
  }
  function save(allowReplace = false) {
    if (externalConflict) {
      status.textContent = "Another app window changed this checklist. Saving is locked to prevent overwriting newer data. Reload this page to continue.";
      status.dataset.state = "warning";
      return false;
    }
    if (corruptStoredData && !allowReplace) {
      status.textContent = "Save blocked to protect damaged existing data. Import a valid backup or choose confirmed reset.";
      status.dataset.state = "warning";
      return false;
    }
    state.savedAt = new Date().toISOString();
    try {
      if (corruptStoredData && corruptRaw !== null) {
        const recoveryKey = KEY + ".recovery";
        const existingRecovery = localStorage.getItem(recoveryKey);
        if (existingRecovery !== null && existingRecovery !== corruptRaw) {
          throw new Error("An earlier recovery copy already exists; refusing to replace it.");
        }
        if (existingRecovery === null) localStorage.setItem(recoveryKey, corruptRaw);
        if (localStorage.getItem(recoveryKey) !== corruptRaw) {
          throw new Error("Recovery copy could not be verified.");
        }
      }
      const serialized = JSON.stringify(state);
      localStorage.setItem(KEY, serialized);
      if (localStorage.getItem(KEY) !== serialized) throw new Error("Saved checklist read-back failed.");
      status.textContent = "Saved on this device only.";
      status.dataset.state = "ok";
      storageAvailable = true;
      corruptStoredData = false;
      corruptRaw = null;
      return true;
    } catch (error) {
      storageAvailable = false;
      status.textContent = error.message || "Could not save on this device. Export a backup before leaving.";
      status.dataset.state = "warning";
      return false;
    } finally {
      updateProgress();
    }
  }
  async function assessBrowserStorage() {
    if (typeof navigator === "undefined" || !navigator.storage) {
      return "Browser storage protection is unavailable. Export a backup regularly.";
    }
    try {
      let persistent = false;
      if (typeof navigator.storage.persisted === "function") {
        persistent = await navigator.storage.persisted();
      }
      if (!persistent && typeof navigator.storage.persist === "function") {
        persistent = await navigator.storage.persist();
      }
      let usageText = "";
      if (typeof navigator.storage.estimate === "function") {
        const estimate = await navigator.storage.estimate();
        if (Number.isFinite(estimate.usage) && Number.isFinite(estimate.quota) && estimate.quota > 0) {
          const percent = Math.min(100, Math.round((estimate.usage / estimate.quota) * 100));
          usageText = " Approximate browser storage use: " + percent + "%.";
        }
      }
      return (persistent
        ? "Browser granted persistent storage; this reduces automatic eviction but is not a backup."
        : "Best-effort browser storage; the browser may evict data. Export a backup regularly.") + usageText;
    } catch (_) {
      return "Storage protection status could not be confirmed. Export a backup regularly.";
    }
  }

  function itemKey(groupId, index) { return groupId + ":" + index; }
  const status = el("p", "readiness-status", "Loading local checklist…");
  const progress = el("p", "readiness-progress", "");
  const groupsHost = el("div", "readiness-groups");
  const customHost = el("div", "readiness-custom");
  const customInput = el("input");
  customInput.type = "text";
  customInput.maxLength = MAX_LABEL;
  customInput.placeholder = "Add your own preparation check";
  customInput.setAttribute("aria-label", "Custom preparation check");
  const addButton = el("button", "", "Add check");
  const exportButton = el("button", "secondary", "Export checklist backup");
  const importButton = el("button", "secondary", "Import checklist backup");
  const resetButton = el("button", "danger", "Reset checklist");
  const fileInput = el("input");
  fileInput.type = "file";
  fileInput.accept = "application/json,.json";
  fileInput.hidden = true;
  const actions = el("div", "row");
  actions.append(exportButton, importButton, resetButton, fileInput);
  host.replaceChildren(
    el("div", "readiness-intro", "A practical preparation checklist. It is a prompt to plan, not a guarantee of safety or a substitute for training, forecasts or official advice."),
    status, progress, groupsHost,
    el("h3", "", "Your own checks"),
    el("div", "row readiness-add", ""),
    customHost, actions
  );
  host.querySelector(".readiness-add").append(customInput, addButton);

  function updateProgress() {
    let total = state.custom.length, done = state.custom.filter(item => item.done).length;
    templates.forEach(group => group.items.forEach((_, index) => {
      total++;
      if (state.checked[itemKey(group.id, index)] === true) done++;
    }));
    progress.textContent = done + " of " + total + " checks complete";
  }
  function render() {
    groupsHost.replaceChildren();
    templates.forEach(group => {
      const card = el("section", "readiness-group");
      card.appendChild(el("h3", "", group.title));
      group.items.forEach((label, index) => {
        const key = itemKey(group.id, index);
        const row = el("label", "readiness-check");
        const box = el("input");
        box.type = "checkbox";
        box.checked = state.checked[key] === true;
        box.disabled = corruptStoredData || externalConflict;
        box.addEventListener("change", () => { const previous = state.checked[key] === true; state.checked[key] = box.checked; if (!save()) { state.checked[key] = previous; box.checked = previous; updateProgress(); } });
        row.append(box, el("span", "", label));
        card.appendChild(row);
      });
      groupsHost.appendChild(card);
    });
    customHost.replaceChildren();
    state.custom.forEach(item => {
      const row = el("div", "readiness-custom-row");
      const label = el("label", "readiness-check");
      const box = el("input");
      box.type = "checkbox";
      box.checked = item.done;
      box.disabled = corruptStoredData || externalConflict;
      box.addEventListener("change", () => { const previous = item.done; item.done = box.checked; if (!save()) { item.done = previous; box.checked = previous; updateProgress(); } });
      label.append(box, el("span", "", item.label));
      const remove = el("button", "danger", "Remove");
      remove.type = "button";
      remove.disabled = corruptStoredData || externalConflict;
      remove.addEventListener("click", () => {
        const previous = state.custom.slice();
        state.custom = state.custom.filter(entry => entry.id !== item.id);
        if (!save()) state.custom = previous;
        render();
      });
      row.append(label, remove);
      customHost.appendChild(row);
    });
    updateProgress();
  }
  addButton.addEventListener("click", () => {
    if (corruptStoredData || externalConflict) { status.textContent = "Checklist changes are locked until saved data is recovered or this page is reloaded."; status.dataset.state = "warning"; return; }
    const label = customInput.value.trim();
    if (!label || label.length > MAX_LABEL || state.custom.length >= MAX_ITEMS) {
      status.textContent = "Enter a check up to " + MAX_LABEL + " characters; maximum " + MAX_ITEMS + " custom checks.";
      status.dataset.state = "warning";
      return;
    }
    const previous = state.custom.slice();
    state.custom.push({ id: "custom-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 8), label, done: false });
    if (save()) customInput.value = "";
    else { state.custom = previous; customInput.value = label; }
    render();
  });
  customInput.addEventListener("keydown", event => { if (event.key === "Enter") addButton.click(); });

  exportButton.addEventListener("click", () => {
    let url = null;
    try {
      const payload = { format: "HARCOM_FIELD_READINESS_BACKUP", version: 1, exportedAt: new Date().toISOString(), data: state };
      const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
      url = URL.createObjectURL(blob);
      const link = el("a");
      link.href = url; link.download = "harcom-field-readiness-backup.json";
      document.body.appendChild(link); link.click(); link.remove();
      status.textContent = "Backup download requested. Check Downloads before leaving.";
      status.dataset.state = "ok";
    } catch (_) {
      status.textContent = "Backup export could not be started. Your saved checklist has not been changed.";
      status.dataset.state = "warning";
    } finally {
      if (url) window.setTimeout(() => URL.revokeObjectURL(url), 1500);
    }
  });
  importButton.addEventListener("click", () => fileInput.click());
  fileInput.addEventListener("change", async () => {
    const file = fileInput.files && fileInput.files[0];
    fileInput.value = "";
    if (!file) return;
    if (file.size > 128 * 1024) {
      status.textContent = "Backup is too large; maximum size is 128 KiB.";
      status.dataset.state = "warning"; return;
    }
    try {
      const payload = JSON.parse(await file.text());
      if (!payload || payload.format !== "HARCOM_FIELD_READINESS_BACKUP" || payload.version !== 1 || !validState(payload.data)) {
        throw new Error("Unsupported or invalid checklist backup.");
      }
      if (!window.confirm("Replace this device's field-readiness checklist with the imported backup?")) return;
      const previous = JSON.parse(JSON.stringify(state));
      Object.keys(state).forEach(key => delete state[key]);
      Object.assign(state, payload.data);
      if (!save(true)) {
        Object.keys(state).forEach(key => delete state[key]);
        Object.assign(state, previous);
      }
      render();
    } catch (error) {
      status.textContent = error.message || "Could not read that checklist backup.";
      status.dataset.state = "warning";
    }
  });
  resetButton.addEventListener("click", () => {
    if (!window.confirm("Reset all field-readiness checks on this device? Export a backup first if you want to keep them.")) return;
    const previous = JSON.parse(JSON.stringify(state));
    state.checked = {}; state.custom = [];
    if (!save(true)) {
      Object.keys(state).forEach(key => delete state[key]);
      Object.assign(state, previous);
    }
    render();
  });
  window.addEventListener("storage", event => {
    // A clear() event has key === null. Treat it as a conflict too: otherwise
    // a stale window could keep editing against data another tab just erased.
    if (event.key !== null && (event.key !== KEY || event.newValue === event.oldValue)) return;
    externalConflict = true;
    addButton.disabled = true;
    customInput.disabled = true;
    importButton.disabled = true;
    resetButton.disabled = true;
    render();
    status.textContent = "Another app window changed this checklist. Reload this page to use the latest saved version; edits are locked to prevent lost updates.";
    status.dataset.state = "warning";
  });

  load();
  addButton.disabled = corruptStoredData || externalConflict;
  customInput.disabled = corruptStoredData || externalConflict;
  render();
  if (storageAvailable) {
    status.textContent = "Saved separately on this device. Checking browser storage protection…";
    status.dataset.state = "ok";
    assessBrowserStorage().then(message => {
      if (storageAvailable && !corruptStoredData && !externalConflict) {
        status.textContent = "Saved separately on this device. " + message;
      }
    });
  }
})();
