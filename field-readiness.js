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
  const el = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  };
  function validState(value) {
    return !!value && typeof value === "object" && !Array.isArray(value) &&
      value.checked && typeof value.checked === "object" && !Array.isArray(value.checked) &&
      Array.isArray(value.custom) && value.custom.length <= MAX_ITEMS &&
      value.custom.every(item => item && typeof item.id === "string" &&
        typeof item.label === "string" && item.label.trim().length > 0 &&
        item.label.length <= MAX_LABEL && typeof item.done === "boolean");
  }
  function load() {
    try {
      const raw = localStorage.getItem(KEY);
      if (!raw) return;
      const parsed = JSON.parse(raw);
      if (!validState(parsed)) throw new Error("Saved readiness data is invalid.");
      Object.assign(state, parsed);
    } catch (error) {
      storageAvailable = false;
      status.textContent = "Local saving unavailable or saved data is invalid. Export/import controls remain available where possible.";
      status.dataset.state = "warning";
    }
  }
  function save() {
    state.savedAt = new Date().toISOString();
    try {
      localStorage.setItem(KEY, JSON.stringify(state));
      status.textContent = "Saved on this device only.";
      status.dataset.state = "ok";
      storageAvailable = true;
    } catch (_) {
      storageAvailable = false;
      status.textContent = "Could not save on this device. Export a backup before leaving.";
      status.dataset.state = "warning";
    }
    updateProgress();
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
        box.addEventListener("change", () => { state.checked[key] = box.checked; save(); });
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
      box.addEventListener("change", () => { item.done = box.checked; save(); });
      label.append(box, el("span", "", item.label));
      const remove = el("button", "danger", "Remove");
      remove.type = "button";
      remove.addEventListener("click", () => {
        state.custom = state.custom.filter(entry => entry.id !== item.id);
        save(); render();
      });
      row.append(label, remove);
      customHost.appendChild(row);
    });
    updateProgress();
  }
  addButton.addEventListener("click", () => {
    const label = customInput.value.trim();
    if (!label || label.length > MAX_LABEL || state.custom.length >= MAX_ITEMS) {
      status.textContent = "Enter a check up to " + MAX_LABEL + " characters; maximum " + MAX_ITEMS + " custom checks.";
      status.dataset.state = "warning";
      return;
    }
    state.custom.push({ id: "custom-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 8), label, done: false });
    customInput.value = "";
    save(); render();
  });
  customInput.addEventListener("keydown", event => { if (event.key === "Enter") addButton.click(); });

  exportButton.addEventListener("click", () => {
    const payload = { format: "HARCOM_FIELD_READINESS_BACKUP", version: 1, exportedAt: new Date().toISOString(), data: state };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const link = el("a");
    link.href = url; link.download = "harcom-field-readiness-backup.json";
    document.body.appendChild(link); link.click(); link.remove();
    URL.revokeObjectURL(url);
    status.textContent = "Checklist backup exported. Store it somewhere safe.";
    status.dataset.state = "ok";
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
      Object.keys(state).forEach(key => delete state[key]);
      Object.assign(state, payload.data);
      save(); render();
    } catch (error) {
      status.textContent = error.message || "Could not read that checklist backup.";
      status.dataset.state = "warning";
    }
  });
  resetButton.addEventListener("click", () => {
    if (!window.confirm("Reset all field-readiness checks on this device? Export a backup first if you want to keep them.")) return;
    state.checked = {}; state.custom = []; save(); render();
  });
  load();
  render();
  if (storageAvailable) {
    status.textContent = "Saved separately on this device. Export a backup to move it.";
    status.dataset.state = "ok";
  }
})();
