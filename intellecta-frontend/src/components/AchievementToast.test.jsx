import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import AchievementToast from "./AchievementToast";

const nightOwl = { displayName: "Night Owl", description: "Studied after 10 PM" };
const streak = { displayName: "On Fire", description: "Seven days in a row", imageUrl: "https://cdn.test/fire.png" };

const advance = (ms) => act(() => { jest.advanceTimersByTime(ms); });

beforeEach(() => jest.useFakeTimers());
afterEach(() => jest.useRealTimers());

test("shows nothing without badges", () => {
  render(<AchievementToast badges={[]} onClose={() => {}} />);

  expect(screen.queryByText("Achievement Unlocked")).not.toBeInTheDocument();
});

test("shows each badge for five seconds, then closes", () => {
  const onClose = jest.fn();
  render(<AchievementToast badges={[nightOwl, streak]} onClose={onClose} />);

  expect(screen.getByRole("heading", { name: "Night Owl" })).toBeInTheDocument();
  expect(screen.getByText("Showing 1 of 2 achievements")).toBeInTheDocument();

  advance(5000);
  expect(screen.getByRole("heading", { name: "On Fire" })).toBeInTheDocument();
  expect(screen.getByRole("img", { name: "On Fire" })).toHaveAttribute("src", "https://cdn.test/fire.png");
  expect(onClose).not.toHaveBeenCalled();

  advance(5000);
  advance(500); // exit animation
  expect(onClose).toHaveBeenCalledTimes(1);
});

test("a single badge has no counter", () => {
  render(<AchievementToast badges={[nightOwl]} onClose={() => {}} />);

  expect(screen.getByText("Studied after 10 PM")).toBeInTheDocument();
  expect(screen.queryByText(/^Showing/)).not.toBeInTheDocument();
});

test("the close button dismisses it early", () => {
  const onClose = jest.fn();
  render(<AchievementToast badges={[nightOwl]} onClose={onClose} />);

  userEvent.click(screen.getByRole("button"));
  expect(onClose).not.toHaveBeenCalled();
  advance(500);

  expect(onClose).toHaveBeenCalledTimes(1);
});
