import { buildCalendar, localToday } from "./calendar";

const now = new Date(2027, 2, 1, 23, 30); // 1 March 2027, late evening local time
const build = (data) => buildCalendar({ userId: "7", now, ...data });
const unfold = (text) => text.replace(/\r\n /g, "");
const values = (text, name) =>
  unfold(text).split("\r\n").filter((l) => l.startsWith(name)).map((l) => l.slice(l.indexOf(":") + 1));

const algebra = { id: 1, subjectId: 4, courseName: "Algebra", examDate: "2027-03-31" };
const midterm = { id: 9, subjectId: 4, subjectName: "Algebra", name: "Midterm", examDate: "2027-03-15" };

test("exams become all-day events that end the next day", () => {
  const text = build({ courses: [algebra], exams: [midterm] });
  expect(values(text, "SUMMARY")).toEqual(["Algebra: Midterm", "Algebra: Exam"]);
  expect(values(text, "DTSTART;VALUE=DATE")).toEqual(["20270315", "20270331"]);
  expect(values(text, "DTEND;VALUE=DATE")).toEqual(["20270316", "20270401"]);
});

test("an exam known to both the schedule and the coverage tracker appears once, with its name", () => {
  const text = build({ courses: [{ ...algebra, examDate: midterm.examDate }], exams: [midterm] });
  expect(values(text, "SUMMARY")).toEqual(["Algebra: Midterm"]);
});

test("today's exam is kept, past and undated ones are left out", () => {
  const text = build({
    courses: [{ ...algebra, examDate: null }],
    exams: [{ ...midterm, name: "Today", examDate: localToday(now) }, { ...midterm, id: 10, examDate: "2027-02-28" }],
  });
  expect(values(text, "SUMMARY")).toEqual(["Algebra: Today"]);
});

test("study blocks run back to back each day from the chosen time, past midnight if needed", () => {
  const block = (date, courseName, hoursAllocated) => ({ date, courseName, hoursAllocated });
  const text = build({
    startTime: "22:30",
    blocks: [block("2027-03-01", "Algebra", 1.5), block("2027-03-01", "History", 0.4), block("2027-03-02", "Algebra", 1), block("2027-03-02", "Art", 0)],
  });
  expect(values(text, "DTSTART")).toEqual(["20270301T223000", "20270302T000000", "20270302T223000"]);
  expect(values(text, "DTEND")).toEqual(["20270302T000000", "20270302T002400", "20270302T233000"]);
});

test("ids are unique and stay the same between exports", () => {
  const data = {
    courses: [algebra], exams: [midterm],
    blocks: [{ date: "2027-03-01", courseName: "A", hoursAllocated: 1 }, { date: "2027-03-01", courseName: "B", hoursAllocated: 1 }],
  };
  const uids = values(build(data), "UID");
  expect(new Set(uids).size).toBe(4);
  expect(values(build({ ...data, now: new Date(2027, 2, 1, 23, 45) }), "UID")).toEqual(uids);
});

test("special characters are escaped and cannot add lines of their own", () => {
  const text = build({ exams: [{ ...midterm, subjectName: "C, C++; \\", name: "Part 1\r\nEND:VCALENDAR" }] });
  expect(values(text, "SUMMARY")).toEqual(["C\\, C++\\; \\\\: Part 1\\nEND:VCALENDAR"]);
  expect(unfold(text).split("\r\n").filter((l) => l === "END:VCALENDAR")).toHaveLength(1);
});

test("long lines are folded at 75 bytes without splitting a character", () => {
  const name = "ریاضی 📚 ".repeat(20);
  const text = build({ exams: [{ ...midterm, name }] });
  text.split("\r\n").forEach((line) => expect(Buffer.byteLength(line, "utf8")).toBeLessThanOrEqual(75));
  expect(values(text, "SUMMARY")).toEqual([`Algebra: ${name}`]);
});

test("returns nothing when there is nothing to export", () => {
  expect(build({ courses: [{ ...algebra, examDate: "2020-01-01" }] })).toBeNull();
});
