import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import Help from "./Help";

function renderAt(path = "/help") {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Help />
    </MemoryRouter>
  );
}

test("every topic in the contents has a section", () => {
  renderAt();

  const contents = screen.getByRole("navigation", { name: "Help topics" });
  const links = within(contents).getAllByRole("link");
  expect(links).toHaveLength(7);
  links.forEach((link) => {
    const section = screen.getByRole("region", { name: link.textContent });
    expect(link.getAttribute("href")).toBe(`/help#${section.id}`);
  });
});

test("explains that budgets repeat and past months keep theirs", () => {
  renderAt();

  const budgets = screen.getByRole("region", { name: "Budgets" });
  expect(budgets).toHaveTextContent("It repeats every month");
  expect(budgets).toHaveTextContent("keep the budget they had");
  expect(
    within(budgets).getByRole("link", { name: "Edit budgets" })
  ).toHaveAttribute("href", "/budgets");
});

test("a link to a topic scrolls to it", () => {
  const scrolledTo = [];
  const original = Element.prototype.scrollIntoView;
  Element.prototype.scrollIntoView = function scrollIntoView() {
    scrolledTo.push(this.id);
  };

  renderAt("/help#budgets");

  expect(scrolledTo).toEqual(["budgets"]);
  Element.prototype.scrollIntoView = original;
});
