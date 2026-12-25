// jest-dom adds custom jest matchers for asserting on DOM nodes.
// allows you to do things like:
// expect(element).toHaveTextContent(/react/i)
// learn more: https://github.com/testing-library/jest-dom
import '@testing-library/jest-dom';

// Give async queries more time on a busy machine; they still finish as soon as the condition holds.
// TransactionContainer.test.jsx occasionally timed out at the 1s default during full-suite runs.
import { configure } from "@testing-library/react";

configure({ asyncUtilTimeout: 3000 });
