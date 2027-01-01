import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import ConfirmDialog from "./ConfirmDialog";

let onClose;
let onConfirm;

beforeEach(() => {
  onClose = jest.fn();
  onConfirm = jest.fn();
});

const dialog = (props) => <ConfirmDialog isOpen onClose={onClose} onConfirm={onConfirm} {...props} />;

test("is hidden while closed", () => {
  render(dialog({ isOpen: false }));

  expect(screen.queryByRole("button", { name: "Delete" })).not.toBeInTheDocument();
});

test("shows the given wording, or a warning by default", () => {
  const { rerender } = render(dialog({ title: "Delete note?", message: "It is gone for good." }));
  expect(screen.getByRole("heading", { name: "Delete note?" })).toBeInTheDocument();
  expect(screen.getByText("It is gone for good.")).toBeInTheDocument();

  rerender(dialog());
  expect(screen.getByRole("heading", { name: "Are you sure?" })).toBeInTheDocument();
  expect(screen.getByText("This action cannot be undone.")).toBeInTheDocument();
});

test("Delete confirms once and closes", () => {
  render(dialog());

  userEvent.click(screen.getByRole("button", { name: "Delete" }));

  expect(onConfirm).toHaveBeenCalledTimes(1);
  expect(onClose).toHaveBeenCalledTimes(1);
});

test("Cancel closes without confirming, and clicking the text does neither", () => {
  render(dialog());

  userEvent.click(screen.getByText("This action cannot be undone."));
  expect(onClose).not.toHaveBeenCalled();

  userEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(onClose).toHaveBeenCalledTimes(1);
  expect(onConfirm).not.toHaveBeenCalled();
});
