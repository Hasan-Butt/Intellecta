import { calculateLevel, nextLevelXp, prevLevelXp, xpProgressPct } from "./levels";

// Level N starts at 100 * N^1.5 total XP: 2 at 282.8, 3 at 519.6, 4 at 800.
test.each([[0, 1], [200, 1], [283, 2], [519, 2], [520, 3], [799, 3], [800, 4], [3163, 10]])(
  "%i XP is level %i",
  (xp, level) => expect(calculateLevel(xp)).toBe(level)
);

test("level bounds meet: one level ends where the next begins", () => {
  expect(prevLevelXp(1)).toBe(0);
  expect(nextLevelXp(1)).toBe(282);
  expect(nextLevelXp(3)).toBe(800);
  for (let level = 2; level < 20; level += 1) expect(prevLevelXp(level)).toBe(nextLevelXp(level - 1));
});

test("progress runs from 0 to 100 within a level and never passes 100", () => {
  expect(xpProgressPct(0, 1)).toBe(0);
  expect(xpProgressPct(141, 1)).toBe(50);
  expect(xpProgressPct(800, 4)).toBe(0);
  expect(xpProgressPct(5000, 1)).toBe(100);
});
