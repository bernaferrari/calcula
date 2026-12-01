import test from "node:test";
import assert from "node:assert/strict";
import { applyKey } from "./keypad.ts";

test("one decimal separator per literal", () => {
  let text = "";
  for (const key of ["1", ".", "2", ".", "3"]) text = applyKey(text, key);
  assert.equal(text, "1.23");
});

test("decimal after an operator starts a new literal with a leading zero", () => {
  assert.equal(applyKey("1.2+", "."), "1.2+0.");
});

test("decimal extends a fresh integer literal", () => {
  assert.equal(applyKey("1.2+3", "."), "1.2+3.");
});

test("decimal inside an exponent is rejected", () => {
  assert.equal(applyKey("1E−12", "."), "1E−12");
});

test("decimal on a shown result starts fresh with a leading zero", () => {
  assert.equal(applyKey("1.23", ".", true), "0.");
});

test("smart parentheses close an open group after an operand", () => {
  assert.equal(applyKey("(1+", "()"), "(1+(");
  assert.equal(applyKey("(1+2", "()"), "(1+2)");
});

test("explicit closing parenthesis only closes what is open", () => {
  assert.equal(applyKey("(1+2", ")"), "(1+2)");
  assert.equal(applyKey("1", ")"), "1");
  assert.equal(applyKey("", ")"), "");
});

test("nested groups close one at a time", () => {
  assert.equal(applyKey("((1", ")"), "((1)");
  assert.equal(applyKey("((1)", ")"), "((1))");
  assert.equal(applyKey("((1))", ")"), "((1))");
});

test("explicit closing parenthesis inside a function call", () => {
  assert.equal(applyKey("sin(2", ")"), "sin(2)");
  assert.equal(applyKey("sin(2)", ")"), "sin(2)");
});

test("a negative shown result is wrapped before a postfix", () => {
  assert.equal(applyKey("−5", "²", true), "(−5)²");
  assert.equal(applyKey("−5", "^", true), "(−5)^");
});

test("a digit on a shown result starts fresh", () => {
  assert.equal(applyKey("42", "7", true), "7");
  assert.equal(applyKey("−5", "sin(", true), "sin(");
});

test("an operator on a shown result continues with it", () => {
  assert.equal(applyKey("42", "+", true), "42+");
});
