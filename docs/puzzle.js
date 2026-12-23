// A small puzzle with the rules of the app. Tile artwork follows TileArt.kt.
(() => {
  const root = document.querySelector(".puzzle");
  const words = JSON.parse(document.getElementById("words").textContent);
  const board = root.querySelector(".board");
  const slots = [...root.querySelectorAll(".slot")];
  const status = root.querySelector(".status p");

  const RED = "#c8321f", GREEN = "#1e7a4c", BLUE = "#23508f", IVORY = "#fbf4e6", SUN = "#e0a01e", LEAF = "#b5541f";
  const circle = (x, y, r, fill) => `<circle cx="${x}" cy="${y}" r="${r}" fill="${fill}"/>`;
  const line = (d, color, width) =>
    `<path d="${d}" stroke="${color}" stroke-width="${width}" stroke-linecap="round" fill="none"/>`;
  const spokes = (n, draw) => Array.from({ length: n }, (_, i) => {
    const a = (i * 2 * Math.PI) / n - Math.PI / 2;
    return draw(Math.cos(a), Math.sin(a));
  }).join("");
  const ring = (x, y, r, color) => circle(x, y, r, color) + circle(x, y, r * 0.62, IVORY) + circle(x, y, r * 0.36, color);
  const stick = (x, y, color) =>
    line(`M${x} ${y - 9}V${y + 9}`, color, 12) + line(`M${x - 6} ${y}h12M${x} ${y - 9}v5M${x} ${y + 4}v5`, IVORY, 2.2);
  const flake = (dx, dy) => {
    const twigs = [-1, 1].map((s) =>
      `M${50 + dx * 20} ${64 + dy * 20}l${(dx * 0.5 - s * dy * 0.87) * 12} ${(dy * 0.5 + s * dx * 0.87) * 12}`).join("");
    return line(`M50 64L${50 + dx * 35} ${64 + dy * 35}${twigs}`, "#2a9db8", 5);
  };

  // Same order as words.tiles.
  const FACES = [
    `<path d="M22 42H78V80H22ZM50 20V110" stroke="${RED}" stroke-width="9" fill="none"/>`,
    ring(50, 64, 31, RED) + spokes(12, (x, y) => circle(50 + 25 * x, 64 + 25 * y, 2.5, IVORY)),
    spokes(6, (x, y) => circle(50 + 22 * x, 64 + 22 * y, 12.5, "#2b7fc4")) + circle(50, 64, 10, "#ffd66b"),
    spokes(8, (x, y) => line(`M${50 + 28 * x} ${64 + 28 * y}L${50 + 38 * x} ${64 + 38 * y}`, SUN, 6)) + circle(50, 64, 20, SUN),
    `<path d="M50 26C88 45 80 87 50 92.5C20 87 12 45 50 26Z" fill="${LEAF}"/>` + line("M50 92V104", LEAF, 5)
      + line("M50 43V87M50 66L35 54M50 66L65 54M50 79L35 68M50 79L65 68", IVORY, 3),
    stick(36, 28, GREEN) + stick(64, 28, GREEN) + stick(50, 64, RED) + stick(36, 100, GREEN) + stick(64, 100, GREEN),
    ring(27, 32, 14, BLUE) + ring(73, 32, 14, GREEN) + ring(50, 64, 14, RED) + ring(27, 96, 14, GREEN) + ring(73, 96, 14, BLUE),
    spokes(6, flake),
    '<path d="M55 32.4A32 32 0 1 0 81.6 68A27 27 0 0 1 55 32.4Z" fill="#44549c"/>',
  ];
  const draw = (face) => `<svg viewBox="0 0 105 138" aria-hidden="true">
    <rect x="1" y="1" width="104" height="137" rx="13" fill="#123a31"/>
    <rect x="1" y="1" width="102.7" height="134" rx="13" fill="#2f7d6b"/>
    <rect x="1" y="1" width="101" height="131" rx="13" fill="#d8cbb2"/>
    <rect x="1" y="1" width="98" height="126" rx="13" fill="#fbf4e6" stroke="#cdbe9f" stroke-width="1.8"/>${FACES[face]}</svg>`;

  // x and y in half tiles, layer, face. Solvable, but not by grabbing whatever is open.
  const DEAL = [[0,0,0,5], [2,0,0,5], [4,0,0,8], [6,0,0,4], [8,0,0,0], [0,2,0,6], [2,2,0,3], [4,2,0,0], [6,2,0,8], [8,2,0,3], [0,4,0,2], [2,4,0,2], [4,4,0,1], [6,4,0,6], [8,4,0,7], [3,1,1,4], [5,1,1,7], [4,3,1,1]];
  const beside = (a, b, dx) => b.z === a.z && b.x === a.x + dx && Math.abs(a.y - b.y) < 2;
  const covers = (a, b) => b.z > a.z && Math.abs(a.x - b.x) < 2 && Math.abs(a.y - b.y) < 2;
  const calm = matchMedia("(prefers-reduced-motion: reduce)");
  let tiles, tray, over;

  const isFree = (t) => !tiles.some((o) => covers(t, o))
    && !(tiles.some((o) => beside(t, o, -2)) && tiles.some((o) => beside(t, o, 2)));

  function refresh() {
    for (const t of tiles) {
      const free = isFree(t) && !over;
      t.button.setAttribute("aria-disabled", String(!free));
      t.button.setAttribute("aria-label", words.tiles[t.face] + (free ? "" : ", " + words.blocked));
    }
    slots.forEach((slot, i) => { slot.innerHTML = i < tray.length ? draw(tray[i]) : ""; });
  }

  function pick(tile) {
    if (over || !tiles.includes(tile)) return;
    if (!isFree(tile)) {
      status.textContent = words.isBlocked;
      return;
    }
    const from = tile.button.getBoundingClientRect();
    const at = tiles.indexOf(tile);
    const hadFocus = document.activeElement === tile.button;
    tiles.splice(at, 1);
    tile.button.remove();

    const twin = tray.indexOf(tile.face);
    const slot = slots[twin < 0 ? tray.length : twin];
    if (twin < 0) tray.push(tile.face); else tray.splice(twin, 1);

    if (!tiles.length) { over = true; status.textContent = words.won; }
    else if (tray.length === 4) { over = true; status.textContent = words.lost; }
    else status.textContent = twin < 0 ? words.picked.replace("%", words.tiles[tile.face]) : words.pair;
    refresh();
    if (hadFocus) (tiles.find((t) => !over && isFree(t))?.button ?? root.querySelector(".again")).focus({ preventScroll: true });
    fly(tile.face, from, slot);
  }

  function fly(face, from, slot) {
    if (calm.matches) return;
    const to = slot.getBoundingClientRect();
    const ghost = document.createElement("div");
    ghost.innerHTML = draw(face);
    ghost.style.cssText = `position:fixed;left:${from.left}px;top:${from.top}px;width:${from.width}px;pointer-events:none;z-index:2`;
    document.body.append(ghost);
    const resting = slot.firstElementChild;
    if (resting) resting.style.visibility = "hidden";
    ghost.animate(
      [{ transformOrigin: "0 0", transform: "none" },
        { transformOrigin: "0 0", transform: `translate(${to.left - from.left}px,${to.top - from.top}px) scale(${to.width / from.width})` }],
      { duration: 170, easing: "ease-out" },
    ).finished.finally(() => {
      ghost.remove();
      if (resting) resting.style.visibility = "";
    });
  }

  function start() {
    board.replaceChildren();
    tray = [];
    over = false;
    tiles = DEAL.map(([x, y, z, face]) => {
      const button = document.createElement("button");
      const tile = { x, y, z, face, button };
      button.type = "button";
      button.className = "tile";
      button.innerHTML = draw(face);
      button.style.left = `${((x * 50 - z * 6) / 505) * 100}%`;
      button.style.top = `${((y * 64 + 8 - z * 8) / 402) * 100}%`;
      button.addEventListener("click", () => pick(tile));
      board.append(button);
      return tile;
    });
    status.textContent = words.intro;
    refresh();
  }

  root.querySelector(".again").addEventListener("click", start);
  root.hidden = false;
  start();
})();
