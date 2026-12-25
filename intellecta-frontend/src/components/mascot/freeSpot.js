// What a student reads or presses. Empty parts of cards and the page background may be stood on.
const SOLID = "a, button, input, textarea, select, img, svg, canvas, video, iframe, [role='button']";
const GAP = 6;
const STEP = 12;

const touches = (rect, area) =>
  rect.width > 1 && rect.height > 1 &&
  rect.right > area.left && rect.left < area.right && rect.bottom > area.top && rect.top < area.bottom;

/** The boxes of all text and controls inside `area`, leaving out the elements in `ignore`. */
export function contentIn(area, ignore = []) {
  const skipped = (node) => ignore.some((element) => element?.contains(node));
  const boxes = [];
  for (const element of document.querySelectorAll(SOLID)) {
    const box = element.getBoundingClientRect();
    if (touches(box, area) && !skipped(element)) boxes.push(box);
  }
  const texts = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  while (texts.nextNode()) {
    const text = texts.currentNode;
    if (!text.data.trim() || !touches(text.parentElement.getBoundingClientRect(), area) || skipped(text)) continue;
    const range = document.createRange();
    range.selectNodeContents(text);
    boxes.push(...[...range.getClientRects()].filter((box) => touches(box, area)));
  }
  return boxes;
}

/** Every left edge where something `width` wide can stand without covering one of the boxes. */
export function freeSpots(boxes, width, screenWidth) {
  const spots = [];
  for (let left = screenWidth - width - STEP; left >= STEP; left -= STEP) {
    if (boxes.every((box) => box.right + GAP <= left || box.left - GAP >= left + width)) spots.push(left);
  }
  return spots;
}

export const nearest = (spots, to) =>
  spots.reduce((best, spot) => (Math.abs(spot - to) < Math.abs(best - to) ? spot : best), spots[0]);

/** The spots that can be reached from `from` without passing in front of content. */
export function walkable(spots, from) {
  const start = spots.indexOf(from);
  if (start < 0) return [];
  const joined = (i) => Math.abs(spots[i] - spots[i - 1]) <= STEP;
  let first = start;
  let last = start;
  while (first > 0 && joined(first)) first--;
  while (last < spots.length - 1 && joined(last + 1)) last++;
  return spots.slice(first, last + 1);
}
