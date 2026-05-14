const players = [
  { name: "Arjun Gowda", role: "Left raider", skill: "Ankle hold escape", village: "Kerehalli" },
  { name: "Meera Patil", role: "Right corner", skill: "Chain tackle timing", village: "Rampura" },
  { name: "Ravi Kumar", role: "All-rounder", skill: "Bonus line reach", village: "Mandya" },
  { name: "Sana Sheikh", role: "Cover defender", skill: "Block and dash", village: "Halli" }
];

const zonePoints = {
  "left-baulk": [59, 28],
  "center-baulk": [74, 30],
  "right-baulk": [90, 29],
  "left-bonus": [59, 72],
  "center-bonus": [74, 70],
  "right-bonus": [90, 72]
};

const state = {
  selectedZone: "center-baulk",
  actions: JSON.parse(localStorage.getItem("ka-actions") || "[]"),
  matches: JSON.parse(localStorage.getItem("ka-matches") || "[]"),
  selectedPlayer: 0,
  momentum: 50,
  subCount: 0
};

const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => Array.from(document.querySelectorAll(selector));

function pct(value, total) {
  return total ? `${Math.round((value / total) * 100)}%` : "0%";
}

function currentPlayer() {
  return players[state.selectedPlayer];
}

function persist() {
  localStorage.setItem("ka-actions", JSON.stringify(state.actions));
  localStorage.setItem("ka-matches", JSON.stringify(state.matches));
}

function actionSummary(actions = state.actions) {
  const raids = actions.filter((a) => a.type === "raid_success" || a.type === "empty_raid");
  const raidSuccess = actions.filter((a) => a.type === "raid_success").length;
  const tackles = actions.filter((a) => a.type === "tackle_success" || a.type === "tackle_miss");
  const tackleSuccess = actions.filter((a) => a.type === "tackle_success").length;
  const emptyRaids = actions.filter((a) => a.type === "empty_raid").length;
  const superTackles = actions.filter((a, index) => a.type === "tackle_success" && index % 5 === 0).length;

  return {
    raids: raids.length,
    raidSuccess,
    tackles: tackles.length,
    tackleSuccess,
    emptyRaids,
    superTackles,
    raidRate: pct(raidSuccess, raids.length),
    tackleRate: pct(tackleSuccess, tackles.length),
    emptyRate: pct(emptyRaids, raids.length)
  };
}

function zoneCounts() {
  return state.actions.reduce((counts, action) => {
    counts[action.zone] = (counts[action.zone] || 0) + 1;
    return counts;
  }, {});
}

function updateStats() {
  const summary = actionSummary();
  $("#raidRate").textContent = summary.raidRate;
  $("#tackleRate").textContent = summary.tackleRate;
  $("#emptyRate").textContent = summary.emptyRate;
  $("#superTackles").textContent = summary.superTackles;
  $("#cardRaid").textContent = `Raid ${summary.raidRate}`;
  $("#cardTackle").textContent = `Tackle ${summary.tackleRate}`;
  $("#cardMomentum").textContent = `Momentum ${state.momentum}`;

  const player = currentPlayer();
  $("#cardName").textContent = player.name;
  $("#cardMeta").textContent = `${player.role} | ${player.skill} | ${player.village}`;

  $("#momentumLabel").textContent = state.momentum;
  $("#momentumBar").style.width = `${state.momentum}%`;
  $("#dangerAlert").textContent = state.momentum < 35
    ? "Danger run building. Consider a substitution or safer empty raid."
    : state.momentum > 68
      ? "Your side has the swing. Push for a bonus or do-or-die pressure."
      : "Balanced phase. Keep the pressure measured.";

  updateHeatmap();
  updateRoute();
  updateSeason();
  updateAdvisor();
  updateLeaderboard();
  makeQr();
  persist();
}

function updateHeatmap() {
  const counts = zoneCounts();
  const max = Math.max(1, ...Object.values(counts));
  $$(".zone").forEach((zone) => {
    const name = zone.dataset.zoneName;
    const heat = counts[name] || 0;
    zone.classList.toggle("hot", heat > 0);
    zone.style.background = `rgba(199, 243, 74, ${heat ? 0.12 + (heat / max) * 0.36 : 0})`;
  });
}

function updateRoute() {
  const recent = state.actions.filter((a) => a.type.includes("raid")).slice(-8);
  const points = [[50, 50], ...recent.map((a) => zonePoints[a.zone] || [74, 50])];
  $("#routeLine").setAttribute("points", points.map((point) => point.join(",")).join(" "));
  const last = points[points.length - 1];
  $("#runner").style.left = `${last[0]}%`;
  $("#runner").style.top = `${last[1]}%`;
}

function addAction(type) {
  const swing = {
    raid_success: 8,
    empty_raid: -3,
    tackle_success: 9,
    tackle_miss: -8
  }[type];

  state.actions.push({
    type,
    zone: state.selectedZone,
    player: currentPlayer().name,
    match: $("#matchName").value,
    time: new Date().toISOString()
  });
  state.momentum = Math.max(0, Math.min(100, state.momentum + swing));
  updateStats();
}

function undo() {
  const last = state.actions.pop();
  if (!last) return;
  const reverse = {
    raid_success: -8,
    empty_raid: 3,
    tackle_success: -9,
    tackle_miss: 8
  }[last.type];
  state.momentum = Math.max(0, Math.min(100, state.momentum + reverse));
  updateStats();
}

function updateSeason() {
  $("#matchCount").textContent = `${state.matches.length} saved matches`;
  const trend = $("#trendChart");
  const source = state.matches.length ? state.matches : [{ summary: actionSummary() }];
  trend.innerHTML = source.slice(-8).map((match) => {
    const rate = parseInt(match.summary.raidRate, 10) || 10;
    return `<span title="${match.name}" style="height:${Math.max(10, rate)}%"></span>`;
  }).join("");
}

function updateAdvisor() {
  const failed = state.actions.filter((a) => a.type === "empty_raid" || a.type === "tackle_miss");
  if (!failed.length) {
    $("#advisorText").textContent = "No weak pattern yet. Log pressure moments to unlock drill advice.";
    return;
  }
  const counts = failed.reduce((acc, action) => {
    acc[action.zone] = (acc[action.zone] || 0) + 1;
    return acc;
  }, {});
  const weakest = Object.entries(counts).sort((a, b) => b[1] - a[1])[0][0].replace("-", " ");
  $("#advisorText").textContent = `Vulnerable zone: ${weakest}. Drill: three-step entry, low center balance, and two recovery exits before the next match.`;
}

function saveMatch() {
  state.matches.push({
    name: $("#matchName").value,
    player: currentPlayer().name,
    summary: actionSummary(),
    actions: state.actions,
    savedAt: new Date().toISOString(),
    highlight: $("#videoLink").value
  });
  state.actions = [];
  state.momentum = 50;
  updateStats();
  $("#syncStatus").textContent = "Saved locally";
}

function makeQr() {
  const seed = `${currentPlayer().name}${state.actions.length}${state.momentum}`;
  $("#qrGrid").innerHTML = Array.from({ length: 49 }, (_, index) => {
    const on = index < 7 || index % 7 === 0 || (seed.charCodeAt(index % seed.length) + index) % 3 !== 0;
    return `<i class="${on ? "" : "off"}"></i>`;
  }).join("");
}

function downloadCard() {
  const player = currentPlayer();
  const summary = actionSummary();
  const svg = `
    <svg xmlns="http://www.w3.org/2000/svg" width="900" height="520" viewBox="0 0 900 520">
      <rect width="900" height="520" rx="30" fill="#14120f"/>
      <rect x="36" y="36" width="828" height="448" rx="22" fill="#7c4a25"/>
      <text x="70" y="104" fill="#c7f34a" font-family="Arial" font-size="28" font-weight="700">KABADDI-ARENA SCOUT CARD</text>
      <text x="70" y="182" fill="#fffaf0" font-family="Arial" font-size="58" font-weight="800">${player.name}</text>
      <text x="70" y="236" fill="#fffaf0" font-family="Arial" font-size="30">${player.role} | ${player.skill}</text>
      <text x="70" y="322" fill="#fffaf0" font-family="Arial" font-size="38">Raid ${summary.raidRate}   Tackle ${summary.tackleRate}   Momentum ${state.momentum}</text>
      <text x="70" y="394" fill="#fffaf0" font-family="Arial" font-size="26">Village: ${player.village} | Highlight: ${$("#videoLink").value}</text>
      <rect x="678" y="118" width="142" height="142" fill="#fffaf0"/>
      <text x="700" y="300" fill="#fffaf0" font-family="Arial" font-size="22">QR Scout Card</text>
    </svg>`;
  const blob = new Blob([svg], { type: "image/svg+xml" });
  const link = document.createElement("a");
  link.href = URL.createObjectURL(blob);
  link.download = `${player.name.replaceAll(" ", "-").toLowerCase()}-scout-card.svg`;
  link.click();
  URL.revokeObjectURL(link.href);
}

function replayRoute() {
  const points = state.actions.filter((a) => a.type.includes("raid")).slice(-8).map((a) => zonePoints[a.zone]);
  if (!points.length) return;
  let index = 0;
  const timer = setInterval(() => {
    const point = points[index];
    $("#runner").style.left = `${point[0]}%`;
    $("#runner").style.top = `${point[1]}%`;
    index += 1;
    if (index >= points.length) clearInterval(timer);
  }, 360);
}

function renderRoster() {
  $("#playerSelect").innerHTML = players.map((player, index) => `<option value="${index}">${player.name}</option>`).join("");
  $("#roster").innerHTML = players.map((player, index) => `
    <div class="player-row">
      <div><strong>${player.name}</strong><br><span>${player.role} | ${player.skill}</span></div>
      <button data-sub="${index}">Sub</button>
    </div>
  `).join("");
}

function renderOpponents() {
  const rivals = [
    ["Nandi Seven", "Heavy right-corner ankle holds"],
    ["Hosur Kings", "Bonus-line traps after two empty raids"],
    ["Canal Warriors", "Late chain tackle on left baulk"]
  ];
  $("#opponentList").innerHTML = rivals.map(([team, pattern]) => `
    <div class="opponent-row"><strong>${team}</strong><span>${pattern}</span></div>
  `).join("");
}

function updateLeaderboard() {
  const summary = actionSummary();
  const rows = [
    [currentPlayer().name, summary.raidSuccess + summary.tackleSuccess],
    ["Devappa", 18],
    ["Kiran Raj", 15],
    ["Bhavani", 13]
  ].sort((a, b) => b[1] - a[1]);
  $("#leaderboard").innerHTML = rows.map((row, index) => `
    <div class="leader-row"><strong>${index + 1}. ${row[0]}</strong><span>${row[1]} impact pts</span></div>
  `).join("");
}

function wireEvents() {
  $$(".primary-action").forEach((button) => button.addEventListener("click", () => addAction(button.dataset.action)));
  $$(".zone-picker button").forEach((button) => button.addEventListener("click", () => {
    state.selectedZone = button.dataset.zone;
    $$(".zone-picker button").forEach((item) => item.classList.toggle("active", item === button));
  }));
  $$(".zone-picker button")[1].classList.add("active");

  $("#undoBtn").addEventListener("click", undo);
  $("#saveMatch").addEventListener("click", saveMatch);
  $("#downloadCard").addEventListener("click", downloadCard);
  $("#replayBtn").addEventListener("click", replayRoute);
  $("#printReport").addEventListener("click", () => window.print());
  $("#playerSelect").addEventListener("change", (event) => {
    state.selectedPlayer = Number(event.target.value);
    updateStats();
  });

  $$(".tabs button").forEach((tab) => tab.addEventListener("click", () => {
    $$(".tabs button").forEach((item) => item.classList.toggle("active", item === tab));
    $$(".tab-panel").forEach((panel) => panel.classList.toggle("active", panel.id === tab.dataset.tab));
  }));

  $("#roster").addEventListener("click", (event) => {
    if (!event.target.matches("button[data-sub]")) return;
    const player = players[Number(event.target.dataset.sub)];
    state.subCount += 1;
    $("#subLog").insertAdjacentHTML("afterbegin", `<div class="sub-row"><strong>${state.subCount}</strong><span>${player.name} rotated for fresh legs</span></div>`);
  });
}

renderRoster();
renderOpponents();
wireEvents();
updateStats();
