const OPERATORS = "+−×÷^";
const POSTFIX = "!²³%";

/**
 * Keeps the expression sensible the way the app does: one operator at a time, postfixes after
 * operands, one decimal separator per literal. When a result is shown, typing a digit or opening
 * a function starts fresh, and a negative answer wrapped in parentheses keeps its value under a
 * postfix or power: (−5)² is 25, −5² is −25.
 */
export function applyKey(text: string, insert: string, resultShown = false): string {
  if (resultShown) {
    if (/^[0-9.(πe√∛]|^(sin|cos|tan|log|ln|abs)/.test(insert)) text = "";
    else if (text.startsWith("−") && (POSTFIX.includes(insert) || insert === "⁻¹" || insert === "^" || insert === "^(1÷")) text = `(${text})`;
  }
  const last = text.at(-1) ?? "";
  const operand = /[0-9.)πe!²³%¹]/.test(last);
  if (insert === "AC") return "";
  if (insert === "⌫") {
    const fn = text.match(/(sin⁻¹|cos⁻¹|tan⁻¹|sin|cos|tan|log|ln|abs)\($/);
    if (fn) return text.slice(0, -fn[0].length);
    if (text.endsWith("⁻¹")) return text.slice(0, -2);
    return text.slice(0, -1);
  }
  if (insert === ".") {
    let start = text.length;
    while (start > 0 && /[0-9.]/.test(text[start - 1])) start--;
    const before = text[start - 1];
    const exponent = before === "E" || (before && "+−-".includes(before) && text[start - 2] === "E");
    if (exponent || text.slice(start).includes(".")) return text;
    return text + (start === text.length ? "0." : ".");
  }
  if (insert === "()" || insert === ")") {
    const open = (text.match(/\(/g) ?? []).length - (text.match(/\)/g) ?? []).length;
    if (open > 0 && operand) return text + ")";
    return insert === "()" ? text + "(" : text;
  }
  if (OPERATORS.includes(insert)) {
    if (!text || "(√∛".includes(last)) return insert === "−" ? (text || "") + "−" : text;
    if (OPERATORS.includes(last)) {
      // A minus after × ÷ ^ is a sign, not a swap: 5×−3, 2^−3 — as in the app.
      if (insert === "−" && "×÷^".includes(last) && last !== "−") return text + "−";
      let base = text;
      while (base && OPERATORS.includes(base.at(-1)!)) base = base.slice(0, -1);
      if (!base || "(√∛".includes(base.at(-1)!)) return text;
      return base + insert;
    }
    return text + insert;
  }
  if (POSTFIX.includes(insert) || insert === "⁻¹" || insert === "^(1÷") return operand ? text + insert : text;
  return text + insert;
}
