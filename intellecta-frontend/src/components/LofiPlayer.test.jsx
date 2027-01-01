import { act, fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import LofiPlayer from "./LofiPlayer";

let player;
let events;

// Stands in for the YouTube IFrame API, which the component loads from the web.
function installYouTube() {
  player = { setVolume: jest.fn(), playVideo: jest.fn(), pauseVideo: jest.fn(), loadVideoById: jest.fn() };
  window.YT = {
    Player: function Player(_element, options) {
      events = options.events;
      return player;
    },
  };
}

const PLAYING = 1;
const ready = () => act(() => events.onReady());
const changeState = (data) => act(() => events.onStateChange({ data }));
// The controls hold only icons: play/pause first, then mute.
const controls = () => screen.getAllByRole("button", { name: "" });

beforeEach(installYouTube);
afterEach(() => {
  delete window.YT;
  delete window.onYouTubeIframeAPIReady;
});

test("offers the tracks and no controls until one is picked", () => {
  render(<LofiPlayer isSessionActive={false} />);
  ready();

  expect(screen.getByRole("button", { name: /Late Night Study/ })).toBeInTheDocument();
  expect(screen.getByText("Pick a track to start")).toBeInTheDocument();
  expect(screen.queryByRole("slider")).not.toBeInTheDocument();
});

test("picking a track plays it", () => {
  render(<LofiPlayer isSessionActive={false} />);
  ready();

  userEvent.click(screen.getByRole("button", { name: /Late Night Study/ }));

  expect(player.loadVideoById).toHaveBeenCalledWith("DEWzT1geuPU");
  expect(player.playVideo).toHaveBeenCalled();
  expect(screen.getByRole("slider")).toHaveValue("100");
  expect(screen.queryByText("Pick a track to start")).not.toBeInTheDocument();
});

test("a click before the player is ready does nothing", () => {
  render(<LofiPlayer isSessionActive={false} />);

  userEvent.click(screen.getByRole("button", { name: /Late Night Study/ }));

  expect(player.loadVideoById).not.toHaveBeenCalled();
  expect(screen.getByText("Pick a track to start")).toBeInTheDocument();
});

test("the play button pauses and resumes", () => {
  render(<LofiPlayer isSessionActive={false} />);
  ready();
  userEvent.click(screen.getByRole("button", { name: /Rainy Day/ }));
  changeState(PLAYING);

  userEvent.click(controls()[0]);
  expect(player.pauseVideo).toHaveBeenCalledTimes(1);

  changeState(2);
  player.playVideo.mockClear();
  userEvent.click(controls()[0]);
  expect(player.playVideo).toHaveBeenCalledTimes(1);
});

test("follows the focus timer once a track is chosen", () => {
  const { rerender } = render(<LofiPlayer isSessionActive={false} />);
  ready();
  rerender(<LofiPlayer isSessionActive />);
  expect(player.playVideo).not.toHaveBeenCalled();

  userEvent.click(screen.getByRole("button", { name: /Nasheed/ }));
  rerender(<LofiPlayer isSessionActive={false} />);
  expect(player.pauseVideo).toHaveBeenCalledTimes(1);

  player.playVideo.mockClear();
  rerender(<LofiPlayer isSessionActive />);
  expect(player.playVideo).toHaveBeenCalledTimes(1);
});

test("mute silences the player and unmute restores the chosen volume", () => {
  render(<LofiPlayer isSessionActive={false} />);
  ready();
  userEvent.click(screen.getByRole("button", { name: /Nasheed/ }));
  const slider = screen.getByRole("slider");

  fireEvent.change(slider, { target: { value: "40" } });
  expect(player.setVolume).toHaveBeenLastCalledWith(40);

  userEvent.click(controls()[1]);
  expect(player.setVolume).toHaveBeenLastCalledWith(0);
  expect(slider).toHaveValue("0");

  userEvent.click(controls()[1]);
  expect(player.setVolume).toHaveBeenLastCalledWith(40);
  expect(slider).toHaveValue("40");
});

test("a finished track starts again", () => {
  render(<LofiPlayer isSessionActive={false} />);
  ready();
  userEvent.click(screen.getByRole("button", { name: /Nasheed/ }));
  player.playVideo.mockClear();

  changeState(0);

  expect(player.playVideo).toHaveBeenCalledTimes(1);
});
