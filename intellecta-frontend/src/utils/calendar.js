// Builds an iCalendar (RFC 5545) file that Google Calendar, Outlook and Apple Calendar can import.

const pad = (n) => String(n).padStart(2, "0");

/** Today as "YYYY-MM-DD" in the student's own time zone. */
export function localToday(now = new Date()) {
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

/** "YYYY-MM-DD" plus minutes, as calendar time without a time zone, so a study block keeps its clock time. */
function stamp(date, minutes) {
  const [y, m, d] = date.split("-").map(Number);
  const iso = new Date(Date.UTC(y, m - 1, d, 0, minutes)).toISOString();
  return iso.slice(0, 19).replace(/[-:]/g, "");
}

const day = (date, plusDays = 0) => stamp(date, plusDays * 24 * 60).slice(0, 8);

const escapeText = (text) =>
  String(text).replace(/[\\;,]/g, (c) => `\\${c}`).replace(/\r\n|\r|\n/g, "\\n");

/** Lines may hold at most 75 bytes; longer ones continue on a line that starts with a space. */
function fold(line) {
  const parts = [];
  let part = "";
  let bytes = 0;
  for (const char of line) {
    const code = char.codePointAt(0);
    const size = code < 0x80 ? 1 : code < 0x800 ? 2 : code < 0x10000 ? 3 : 4;
    if (bytes + size > 75) {
      parts.push(part);
      part = " ";
      bytes = 1;
    }
    part += char;
    bytes += size;
  }
  return [...parts, part].join("\r\n");
}

function examEvents({ courses, exams, today }) {
  // A course and a coverage exam can describe the same exam; keep the one that has a name.
  const named = new Set(exams.map((e) => `${e.subjectId}|${e.examDate}`));
  return [
    ...exams.map((e) => ({ uid: `exam-${e.id}`, date: e.examDate, title: `${e.subjectName}: ${e.name}` })),
    ...courses
      .filter((c) => !named.has(`${c.subjectId}|${c.examDate}`))
      .map((c) => ({ uid: `course-${c.id}`, date: c.examDate, title: `${c.courseName}: Exam` })),
  ]
    .filter((e) => e.date && e.date >= today)
    .map((e) => ({
      uid: e.uid,
      lines: [
        `DTSTART;VALUE=DATE:${day(e.date)}`,
        `DTEND;VALUE=DATE:${day(e.date, 1)}`,
        `SUMMARY:${escapeText(e.title)}`,
        "TRANSP:TRANSPARENT",
      ],
    }));
}

/** The plan only says how long to study each day, so the blocks run back to back from the chosen time. */
function studyEvents({ blocks, startTime }) {
  const [hours, minutes] = startTime.split(":").map(Number);
  const days = {};
  return blocks.flatMap((block) => {
    const length = Math.round(block.hoursAllocated * 60);
    if (length <= 0) return [];
    const plan = (days[block.date] = days[block.date] || { next: hours * 60 + minutes, count: 0 });
    const start = plan.next;
    plan.next += length;
    plan.count += 1;
    return [{
      uid: `study-${block.date}-${plan.count}`,
      lines: [
        `DTSTART:${stamp(block.date, start)}`,
        `DTEND:${stamp(block.date, plan.next)}`,
        `SUMMARY:${escapeText(`Study ${block.courseName}`)}`,
      ],
    }];
  });
}

/** Returns the calendar text, or null when there is nothing to export. */
export function buildCalendar({ userId, courses = [], exams = [], blocks = [], startTime = "17:00", now = new Date() }) {
  const events = [
    ...examEvents({ courses, exams, today: localToday(now) }),
    ...studyEvents({ blocks, startTime }),
  ];
  if (events.length === 0) return null;

  const created = `${now.toISOString().slice(0, 19).replace(/[-:]/g, "")}Z`;
  return [
    "BEGIN:VCALENDAR",
    "VERSION:2.0",
    "PRODID:-//Intellecta//Study Schedule//EN",
    "CALSCALE:GREGORIAN",
    ...events.flatMap(({ uid, lines }) => [
      "BEGIN:VEVENT",
      // Stable ids let a calendar app update an event instead of adding it twice.
      `UID:${uid}-user-${userId}@intellecta`,
      `DTSTAMP:${created}`,
      ...lines,
      "END:VEVENT",
    ]),
    "END:VCALENDAR",
    "",
  ].map(fold).join("\r\n");
}

export function downloadCalendar(text, fileName = "intellecta-schedule.ics") {
  const url = URL.createObjectURL(new Blob([text], { type: "text/calendar;charset=utf-8" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  // Revoking at once can cancel the download in some browsers.
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
