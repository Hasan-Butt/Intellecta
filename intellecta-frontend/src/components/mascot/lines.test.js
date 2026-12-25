import { cheerFor, createSpeaker } from "./lines";

const facts = {
  name: "Sara", streakDays: 0, studiedToday: false, level: 2, xpToNextLevel: 40, reviewsDue: 0, nextExam: null, weakestSubject: null,
};
const exam = (daysLeft, topicsLeft, topics = 4) => ({ nextExam: { name: "Physics Midterm", daysLeft, topics, topicsLeft } });

const first = (changes) => createSpeaker(() => 0)({ ...facts, ...changes });

test.each([
  ["a close exam with topics left", exam(3, 2), "concerned", "Physics Midterm is in 3 days and 2 topics still need you."],
  ["an exam tomorrow with one topic left", exam(1, 1), "concerned", "Physics Midterm is tomorrow and 1 topic still needs you."],
  ["an exam further away", exam(10, 2), "idle", "Physics Midterm is in 10 days and 2 topics still need you."],
  ["an exam that is fully prepared", exam(0, 0), "happy", "Physics Midterm is today and you've learned every topic. You're ready!"],
  ["an exam without topics", exam(5, 0, 0), "idle", "Physics Midterm is in 5 days. Add its topics and I'll keep track of what's left."],
  ["a streak in danger", { streakDays: 6 }, "concerned", "Your 6-day streak ends tonight unless you study. A short session will do."],
  ["a streak that is safe", { streakDays: 6, studiedToday: true }, "happy", "You've studied today, so your 6-day streak is safe."],
  ["no streak", {}, "idle", "One focus session today starts a new streak."],
])("%s comes first", (_, changes, mood, text) => {
  expect(first(changes)).toMatchObject({ mood, text });
});

test("an exam months away is not mentioned", () => {
  expect(first(exam(60, 3)).text).not.toContain("Midterm");
});

test("asking again goes through every subject and comes back to the first", () => {
  const speak = createSpeaker(() => 0);
  const all = { ...facts, ...exam(2, 1), streakDays: 3, reviewsDue: 1, weakestSubject: { name: "Physics", topics: 4, topicsLearned: 1 } };
  const said = Array.from({ length: 7 }, () => speak(all).text);

  expect(said[2]).toBe("1 review is due. Reviewing now makes it stick.");
  expect(said[3]).toBe("Physics has the most room to grow: 1 of 4 topics learned.");
  expect(said[4]).toBe("40 XP to level 3. A full pomodoro gives you 50.");
  expect(said[5]).toContain("Hi Sara!");
  expect(said[6]).toBe("1 topic to go for Physics Midterm, and it's in 2 days. Shall we take one now?");
});

test("the same line is never used twice in a row, whatever the dice say", () => {
  for (const dice of [0, 0.5, 0.99]) {
    const speak = createSpeaker(() => dice);
    const streakLines = Array.from({ length: 9 }, () => speak(facts).text).filter((_, i) => i % 3 === 0);
    expect(streakLines[0]).not.toBe(streakLines[1]);
    expect(streakLines[1]).not.toBe(streakLines[2]);
  }
});

test("full coverage is cheered", () => {
  const speak = createSpeaker(() => 0);
  const done = { ...facts, weakestSubject: { name: "Physics", topics: 4, topicsLearned: 4 } };
  speak(done);
  expect(speak(done)).toMatchObject({ mood: "cheering", text: "Every topic in every subject is learned. Wow!" });
});

test("no line contains a missing value", () => {
  const cases = [facts, { ...facts, ...exam(0, 1, 1) }, { ...facts, ...exam(1, 0) }, { ...facts, streakDays: 1, studiedToday: true }, { ...facts, studiedToday: true }];
  for (const known of cases) {
    for (const dice of [0, 0.4, 0.8]) {
      const speak = createSpeaker(() => dice);
      for (let i = 0; i < 20; i++) expect(speak(known).text).not.toMatch(/undefined|null|NaN|\b0-day/);
    }
  }
});

test("earned XP is cheered with the amount", () => {
  expect(cheerFor(50, () => 0)).toEqual({ mood: "cheering", text: "+50 XP! Well earned." });
});
