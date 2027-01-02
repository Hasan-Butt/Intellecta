export const MASCOT_NAME = "Tomo";

const count = (n, word) => `${n} ${word}${n === 1 ? "" : "s"}`;
const when = (days) => (days === 0 ? "today" : days === 1 ? "tomorrow" : `in ${days} days`);
const EXAM_SOON = 14;
const EXAM_CLOSE = 3;

const STUDY = { label: "Start a session", to: "/focus" };
const TOPICS = { label: "Open coverage tracker", to: "/coverage" };
const REVIEW = { label: "Review now", to: "/light-review" };

function exam({ nextExam }) {
  if (!nextExam || nextExam.daysLeft > EXAM_SOON) return null;
  const { name, daysLeft, topics, topicsLeft } = nextExam;
  const day = when(daysLeft);
  if (topics === 0) {
    return { mood: "idle", action: TOPICS, lines: [
      `${name} is ${day}. Add its topics and I'll keep track of what's left.`,
      `${name} is ${day}, but I don't know its topics yet. Want to add them?`,
    ] };
  }
  if (topicsLeft === 0) {
    return { mood: "happy", action: REVIEW, lines: [
      `${name} is ${day} and you've learned every topic. You're ready!`,
      `Nothing left to learn for ${name}. It's ${day}, so a light review is enough.`,
      `All ${count(topics, "topic")} done for ${name} ${day}. That's how it's done!`,
    ] };
  }
  return { mood: daysLeft <= EXAM_CLOSE ? "concerned" : "idle", action: TOPICS, lines: [
    `${name} is ${day} and ${count(topicsLeft, "topic")} still ${topicsLeft === 1 ? "needs" : "need"} you.`,
    `${count(topicsLeft, "topic")} to go for ${name}, and it's ${day}. Shall we take one now?`,
    `You've learned ${topics - topicsLeft} of ${count(topics, "topic")} for ${name}. The exam is ${day}.`,
  ] };
}

function streak({ streakDays, studiedToday }) {
  if (studiedToday && streakDays > 0) {
    return { mood: "happy", lines: [
      `You've studied today, so your ${streakDays}-day streak is safe.`,
      `Day ${streakDays} of your streak is done. See you tomorrow?`,
      `Streak: ${count(streakDays, "day")}. Today already counts!`,
    ] };
  }
  if (streakDays > 0) {
    return { mood: "concerned", action: STUDY, lines: [
      `Your ${streakDays}-day streak ends tonight unless you study. A short session will do.`,
      `No session yet today. Let's keep those ${count(streakDays, "day")} going!`,
      `Psst, your streak is at ${count(streakDays, "day")}. One session today makes it ${streakDays + 1}.`,
    ] };
  }
  return { mood: "idle", action: STUDY, lines: [
    "One focus session today starts a new streak.",
    "No streak right now. Today is a good day for day one.",
    "Every long streak starts with one session. Ready?",
  ] };
}

function reviews({ reviewsDue }) {
  if (!reviewsDue) return null;
  return { mood: "idle", action: REVIEW, lines: [
    `${count(reviewsDue, "review")} ${reviewsDue === 1 ? "is" : "are"} due. Reviewing now makes it stick.`,
    `Your review queue has ${count(reviewsDue, "item")} waiting.`,
    `Got a few minutes? ${count(reviewsDue, "review")} would fit.`,
  ] };
}

function coverage({ weakestSubject }) {
  if (!weakestSubject) return null;
  const { name, topics, topicsLearned } = weakestSubject;
  const percent = Math.floor((topicsLearned / topics) * 100);
  if (topicsLearned === topics) {
    return { mood: "cheering", lines: [
      "Every topic in every subject is learned. Wow!",
      "100% coverage everywhere. I'm one proud tomato.",
    ] };
  }
  return { mood: "idle", action: TOPICS, lines: [
    `${name} has the most room to grow: ${topicsLearned} of ${count(topics, "topic")} learned.`,
    `You're at ${percent}% in ${name}. One more topic makes it ${Math.floor(((topicsLearned + 1) / topics) * 100)}%.`,
    `${count(topics - topicsLearned, "topic")} left in ${name}. Pick the easiest one first?`,
  ] };
}

function level({ level: current, xpToNextLevel }) {
  return { mood: "happy", action: STUDY, lines: [
    `${xpToNextLevel} XP to level ${current + 1}. A full pomodoro gives you 50.`,
    `You're level ${current}. Only ${xpToNextLevel} XP to the next one.`,
  ] };
}

function motivation({ name }) {
  return { mood: "happy", lines: [
    `Hi ${name}! Small steps every day beat one long night.`,
    "Stuck? Explain it out loud, as if I were the student.",
    "Phone away, timer on. 25 minutes is all it takes.",
    "Breaks count too. Drink some water!",
    `I like your style, ${name}. Keep going.`,
  ] };
}

// The most urgent subject comes first.
const TALKS = { exam, streak, reviews, coverage, level, motivation };

/** Makes a function that returns the next thing to say, going round the subjects and never repeating a line twice in a row. */
export function createSpeaker(random = Math.random) {
  let turn = 0;
  const lastLine = {};
  return (facts) => {
    const talks = Object.entries(TALKS).map(([key, talk]) => [key, talk(facts)]).filter(([, talk]) => talk);
    const [key, { mood, action, lines }] = talks[turn++ % talks.length];
    const fresh = lines.filter((_, i) => i !== lastLine[key]);
    const text = fresh[Math.floor(random() * fresh.length)];
    lastLine[key] = lines.indexOf(text);
    return { mood, action, text };
  };
}

export const cheerFor = (xp, random = Math.random) => {
  const lines = [`+${xp} XP! Well earned.`, `${xp} XP richer. I saw that!`, `Yes! Another ${xp} XP.`];
  return { mood: "cheering", text: lines[Math.floor(random() * lines.length)] };
};
