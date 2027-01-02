import { contentIn, freeSpots, nearest, walkable } from "./freeSpot";

const box = (left, right, top = 700, bottom = 780) => ({ left, right, top, bottom, width: right - left, height: bottom - top });

test("an empty strip can be used from edge to edge", () => {
  const spots = freeSpots([], 72, 1000);
  expect(Math.max(...spots)).toBe(1000 - 72 - 12);
  expect(Math.min(...spots)).toBeGreaterThanOrEqual(12);
});

test("a spot never overlaps content", () => {
  const content = [box(0, 300), box(420, 700)];
  const spots = freeSpots(content, 72, 1000);
  expect(spots.length).toBeGreaterThan(0);
  for (const left of spots) {
    for (const { left: from, right: to } of content) expect(left + 72 <= from || left >= to).toBe(true);
  }
  expect(spots.some((left) => left > 300 && left < 420)).toBe(true);
});

test("a full strip leaves no spot", () => {
  expect(freeSpots([box(0, 1000)], 72, 1000)).toEqual([]);
});

test("the nearest spot is the shortest way", () => {
  expect(nearest([900, 500, 100], 450)).toBe(500);
});

test("only spots without content in between can be walked to", () => {
  const spots = freeSpots([box(400, 500)], 72, 1000);
  const right = Math.max(...spots);

  const reachable = walkable(spots, right);

  expect(Math.min(...reachable)).toBeGreaterThan(500);
  expect(reachable).toEqual(spots.filter((left) => left > 500));
  expect(walkable(spots, 450)).toEqual([]);
});

test("controls and text count as content, empty boxes and ignored elements do not", () => {
  document.body.innerHTML = `<div id="card"><button id="press">Go</button><p id="text">Read me</p><p id="above">Higher up</p></div><div id="me"><button id="own">x</button></div>`;
  const inStrip = box(10, 60);
  const place = { press: inStrip, own: inStrip, card: box(0, 900), text: box(100, 200), above: box(100, 200, 100, 120) };
  for (const [id, rect] of Object.entries(place)) document.getElementById(id).getBoundingClientRect = () => rect;
  const createRange = jest.spyOn(document, "createRange").mockImplementation(() => {
    let node;
    return { selectNodeContents: (text) => { node = text; }, getClientRects: () => [node.parentElement.getBoundingClientRect()] };
  });

  const found = contentIn({ left: 0, right: 1000, top: 690, bottom: 770 }, [document.getElementById("me")]);

  // "Go" counts twice, as a button and as its text.
  expect(found).toEqual([place.press, place.press, place.text]);
  createRange.mockRestore();
});
