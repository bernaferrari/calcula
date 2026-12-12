import Decimal from "decimal.js";

// Keep presentation rounding separate from arithmetic, including across presses of equals.
const Dec = Decimal.clone({ precision: 64 });

/**
 * A small evaluator for the site's keypad demo, speaking the app's language: × ÷ − ^, √ ∛, x² x³
 * x! x⁻¹ %, sin cos tan (in degrees, the app's default) and their inverses, ln log abs, π e.
 * Open parentheses close themselves at the end, as in the app. Returns null while incomplete.
 */
export function evaluate(text: string): number | null {
  return evaluateWithFeedback(text).value;
}

/** The value, or a user-facing reason there isn't one; unfinished input only ever reads as a
 * generic problem — the demo never guesses what you meant from raw text. */
export function evaluateWithFeedback(text: string): { value: number | null; error: string | null } {
  const { value, error } = parse(text, undefined, asNumber);
  return { value: value?.toNumber() ?? null, error };
}

export type Answer = { label: string; value: Decimal };

export function calculate(text: string, answer?: Answer): { value: Decimal | null; error: string | null } {
  return parse(text, answer, finite);
}

// Keep the Number adapter strict about overflow and underflow. The keypad can
// display scientific notation across the full app range without using Number.
function asNumber(value: Decimal): Decimal {
  const n = value.toNumber();
  if (!Number.isFinite(n) || (!value.isZero() && n === 0)) throw new CalculationError("No finite real result.");
  return value;
}

function parse(text: string, answer: Answer | undefined, check: typeof finite) {
  if (!text.trim()) return { value: null, error: null };
  try {
    const parser = new Parser(text, answer, check);
    const value = check(parser.expression());
    parser.end();
    return { value, error: null };
  } catch (reason) {
    return { value: null, error: reason instanceof CalculationError ? reason.message : "Check the expression." };
  }
}

/** Repeat only a final top-level operation with a numeric operand, as in Calculator.kt. */
export function repeatOperation(expression: string, answer: Answer) {
  const match = /[+−×÷^]−?(?:\d+(?:\.\d+)?|\.\d+)(?:E[+−-]?\d+)?$/.exec(expression);
  if (!match || !match.index || "+−×÷^√∛E".includes(expression[match.index - 1])) return null;
  const before = expression.slice(0, match.index);
  if (before.split("(").length !== before.split(")").length) return null;
  const label = answer.label.startsWith("−") ? `(${answer.label})` : answer.label;
  const text = label + match[0];
  return { text, ...calculate(text, { ...answer, label }) };
}

/** Up to 12 significant digits, without trailing zeros or float noise. */
export function format(value: number | Decimal): string {
  const rounded = new Dec(value).toSignificantDigits(12);
  const text = rounded.e >= 12 || rounded.e < -9 ? rounded.toExponential() : rounded.toFixed();
  return text.replace("e", "E").replaceAll("-", "−");
}

class CalculationError extends Error {}

function finite(v: Decimal): Decimal {
  if (!v.isFinite()) throw new CalculationError("No finite real result.");
  if (v.e < -10000 || v.abs().gt("1e10000")) throw new CalculationError("Result outside calculator range.");
  return v;
}

// A recurring quotient cannot be reconstructed from its rounded decimal digits.
// Keep reduced fractions alongside results, bounding growth on repeated squaring.
type Ratio = [bigint, bigint];
const ratios = new WeakMap<Decimal, Ratio>();
function ratio(value: Decimal): Ratio {
  const saved = ratios.get(value);
  if (saved) return saved;
  const digits = value.toFixed();
  const dot = digits.indexOf(".");
  if (dot < 0) return [BigInt(digits), BigInt(1)];
  return reducedRatio(BigInt(digits.replace(".", "")), BigInt(10) ** BigInt(digits.length - dot - 1));
}

function reducedRatio(n: bigint, d: bigint): Ratio {
  if (d < 0) { n = -n; d = -d; }
  let a = n < 0 ? -n : n;
  let b = d;
  while (b) [a, b] = [b, a % b];
  return [n / a, d / a];
}

function fraction(top: bigint, bottom: bigint): Decimal {
  const [n, d] = reducedRatio(top, bottom);
  const numerator = n.toString();
  const denominator = d.toString();
  const value = finite(d === BigInt(1) ? new Dec(numerator) : new Dec(numerator).div(denominator));
  if (numerator.length + denominator.length <= 2048) ratios.set(value, [n, d]);
  return value;
}

function add(a: Decimal, b: Decimal): Decimal {
  const [n, d] = ratio(a);
  const [m, q] = ratio(b);
  return fraction(n * q + m * d, d * q);
}

function negate(value: Decimal): Decimal {
  const result = value.negated();
  const saved = ratios.get(value);
  if (saved) ratios.set(result, [-saved[0], saved[1]]);
  return result;
}

function divide(a: Decimal, b: Decimal): Decimal {
  if (b.isZero()) throw new CalculationError("Cannot divide by zero.");
  const [n, d] = ratio(a);
  const [m, q] = ratio(b);
  return fraction(n * q, d * m);
}

// Two identical real square roots multiply back to the radicand. An epsilon-based zero
// threshold would also erase legitimate tiny differences.
const radicands = new WeakMap<Decimal, Decimal>();
function squareRoot(x: Decimal): Decimal {
  const root = finite(x.sqrt());
  radicands.set(root, x);
  return root;
}

function multiply(a: Decimal, b: Decimal): Decimal {
  const x = radicands.get(a);
  const y = radicands.get(b);
  if (x && y && x.eq(y)) return x;
  const [n, d] = ratio(a);
  const [m, q] = ratio(b);
  return fraction(n * m, d * q);
}

const FUNCTIONS = ["sin⁻¹", "cos⁻¹", "tan⁻¹", "sin", "cos", "tan", "log", "abs", "ln"] as const;
const PI = Dec.acos(-1);

class Parser {
  private i = 0;
  private percent = false;
  private readonly s: string;
  private readonly answer?: Answer;
  private readonly check: typeof finite;
  constructor(s: string, answer: Answer | undefined, check: typeof finite) {
    this.check = check;
    this.s = s;
    if (answer && s.startsWith(answer.label) && !/[0-9.E]/.test(s[answer.label.length] ?? "")) {
      this.answer = answer;
    }
  }

  end() {
    // Unclosed parentheses close themselves at the very end; anything left over — a stray
    // closing one included — is not an expression.
    if (this.i !== this.s.length) throw new Error("trailing");
  }

  expression(): Decimal {
    let v = this.term();
    for (;;) {
      if (this.eat("+")) { const r = this.term(); v = add(v, this.percent ? multiply(v, r) : r); }
      else if (this.eat("−")) { const r = this.term(); v = add(v, negate(this.percent ? multiply(v, r) : r)); }
      else return v;
    }
  }

  private term(): Decimal {
    let v = this.unary();
    for (;;) {
      if (this.eat("×")) { v = multiply(v, this.unary()); this.percent = false; }
      else if (this.eat("÷")) { v = divide(v, this.unary()); this.percent = false; }
      // 2π, 3(4), 2sin(30): side by side means multiply.
      else if (this.startsPrimary()) { v = multiply(v, this.power()); this.percent = false; }
      else return v;
    }
  }

  private unary(): Decimal {
    if (this.eat("−")) return negate(this.unary());
    return this.power();
  }

  private power(): Decimal {
    const base = this.postfix();
    if (this.eat("^")) {
      const exponent = this.unary();
      const result = power(base, exponent);
      // Percent is a postfix of the exponent, not of the power: 4^50% is 4^0.5, and adding it
      // to something adds 2, not two of the something. A bare unary minus keeps its percent.
      this.percent = false;
      return result;
    }
    return base;
  }

  private postfix(): Decimal {
    let percent = false;
    let v = this.check(finite(this.primary()));
    for (;;) {
      if (this.eat("²")) { v = multiply(v, v); percent = false; }
      else if (this.eat("³")) { v = multiply(multiply(v, v), v); percent = false; }
      else if (this.eat("⁻¹")) { v = divide(new Dec(1), v); percent = false; }
      else if (this.eat("%")) { v = divide(v, new Dec(100)); percent = true; }
      else if (this.eat("!")) { v = factorial(v); percent = false; }
      else { this.percent = percent; return this.check(v); }
    }
  }

  /** Signs in front of a root's operand, as the keypad offers them: ∛−8 is ∛(−8), and the root
   * keeps postfix precedence so ∛−8^2 is (∛−8)^2. */
  private signedPostfix(): Decimal {
    let negative = false;
    for (;;) {
      if (this.eat("−")) negative = !negative;
      else if (!this.eat("+")) break;
    }
    const arg = this.postfix();
    return negative ? negate(arg) : arg;
  }

  private primary(): Decimal {
    if (this.answer) {
      const { label, value } = this.answer;
      if (this.i === 0 && this.eat(label)) return value;
      if (this.i === 1 && label.startsWith("−") && this.eat(label.slice(1))) return negate(value);
    }
    if (this.eat("(")) return this.group();
    if (this.eat("π")) return PI;
    if (this.eat("√")) return squareRoot(this.signedPostfix());
    if (this.eat("∛")) return this.signedPostfix().cbrt();
    for (const name of FUNCTIONS) {
      if (this.s.startsWith(name + "(", this.i)) {
        this.i += name.length + 1;
        return apply(name, this.group());
      }
    }
    if (this.eat("e")) return Dec.exp(1);
    const match = /^(\d+\.?\d*|\.\d+)(?:E[+−-]?\d+)?/.exec(this.s.slice(this.i));
    if (!match) throw new Error("expected a number");
    this.i += match[0].length;
    // A second dot makes a new malformed literal, not implicit multiplication: 1.2.3 is invalid.
    if (this.peek() === ".") throw new Error("misplaced decimal separator");
    const literal = new Dec(match[0].replaceAll("−", "-"));
    if (literal.isZero() && /[1-9]/.test(match[0].split("E")[0])) {
      throw new CalculationError("No finite real result.");
    }
    return finite(literal);
  }

  /** The inside of a parenthesis; its `)` may still be missing at the end. */
  private group(): Decimal {
    const v = this.expression();
    if (!this.eat(")") && this.i < this.s.length) throw new Error("expected )");
    return v;
  }

  private startsPrimary() {
    const c = this.peek();
    return c != null && /[0-9.(π√∛e]/.test(c) || FUNCTIONS.some((f) => this.s.startsWith(f + "(", this.i));
  }

  private peek() {
    return this.s[this.i];
  }

  private eat(token: string) {
    if (!this.s.startsWith(token, this.i)) return false;
    this.i += token.length;
    return true;
  }
}

// Subtract the nearest quarter turn before converting to radians. This keeps the
// sign of tiny offsets from a pole even for angles beyond Number precision.
function circularDegrees(name: "sin" | "cos" | "tan", angle: Decimal): Decimal {
  const reduced = angle.mod(360);
  const q = reduced.div(90).round().toNumber();
  const offset = reduced.minus(q * 90);
  const radians = offset.times(PI).div(180);
  const s = offset.abs().eq(30) ? offset.div(60) : radians.sin();
  const c = offset.abs().eq(45) ? s.abs() : radians.cos();
  const sine = [s, c, s.negated(), c.negated()][q & 3];
  const cosine = [c, s.negated(), c.negated(), s][q & 3];
  return name === "sin" ? sine : name === "cos" ? cosine : sine.div(cosine);
}

function apply(name: (typeof FUNCTIONS)[number], x: Decimal): Decimal {
  switch (name) {
    case "sin": case "cos": case "tan": return circularDegrees(name, x);
    case "sin⁻¹": return x.abs().eq(0.5) ? x.times(60) : x.asin().div(PI).times(180);
    case "cos⁻¹": return x.abs().eq(0.5) ? new Dec(90).minus(x.times(60)) : x.acos().div(PI).times(180);
    case "tan⁻¹": return x.abs().eq(1) ? x.times(45) : x.atan().div(PI).times(180);
    case "ln": return x.ln();
    case "log": return x.log(10);
    case "abs": return x.isNegative() ? negate(x) : x;
  }
}

function power(base: Decimal, exponent: Decimal): Decimal {
  if (exponent.eq(2)) return multiply(base, base);
  if (exponent.isInteger() && exponent.abs().lte(2048)) {
    const [n, d] = ratio(base);
    const k = BigInt(exponent.abs().toFixed());
    if (n.toString().length * Number(k) <= 2048 && d.toString().length * Number(k) <= 2048) {
      if (exponent.lt(0) && !n) throw new CalculationError("Cannot divide by zero.");
      return exponent.lt(0) ? fraction(d ** k, n ** k) : fraction(n ** k, d ** k);
    }
  }
  if (base.gte(0) || exponent.isInteger()) {
    const result = finite(base.pow(exponent));
    if (!base.isZero() && result.isZero()) throw new CalculationError("No finite real result.");
    return result;
  }
  const [p, q] = ratio(exponent);
  if (q % BigInt(2) === BigInt(0)) throw new CalculationError("No finite real result.");
  const magnitude = q === BigInt(3) ? base.abs().cbrt().pow(p.toString()) : base.abs().pow(exponent);
  return finite(p % BigInt(2) ? magnitude.negated() : magnitude);
}

function factorial(n: Decimal): Decimal {
  if (!n.isInteger() || n.lt(0) || n.gt(3000)) throw new CalculationError("No finite real result.");
  let r = BigInt(1);
  const limit = n.toNumber();
  for (let k = 2; k <= limit; k++) r *= BigInt(k);
  return new Dec(r.toString());
}
