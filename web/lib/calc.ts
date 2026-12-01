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
  if (!text.trim()) return { value: null, error: null };
  try {
    const parser = new Parser(text);
    const value = parser.expression();
    parser.end();
    return Number.isFinite(value) ? { value, error: null } : { value: null, error: "No finite real result." };
  } catch (reason) {
    return { value: null, error: reason instanceof CalculationError ? reason.message : "Check the expression." };
  }
}

/** Up to 12 significant digits, without trailing zeros or float noise. */
export function format(value: number): string {
  if (Object.is(value, -0)) value = 0;
  const precise = Number.parseFloat(value.toPrecision(12));
  const rounded = Number.isFinite(precise) ? precise : value;
  const text = Math.abs(rounded) >= 1e12 || (rounded !== 0 && Math.abs(rounded) < 1e-9)
    ? rounded.toExponential().replace(/(\.\d*?)0+e/, "$1e").replace(/\.e/, "e")
    : String(rounded);
  return text.replace("e", "E").replaceAll("-", "−");
}

class CalculationError extends Error {}

function finite(v: number): number {
  if (!Number.isFinite(v)) throw new CalculationError("No finite real result.");
  return v;
}

function divide(a: number, b: number): number {
  if (b === 0) throw new CalculationError("Cannot divide by zero.");
  return finite(a / b);
}

const FUNCTIONS = ["sin⁻¹", "cos⁻¹", "tan⁻¹", "sin", "cos", "tan", "log", "abs", "ln"] as const;
const RAD = Math.PI / 180;

class Parser {
  private i = 0;
  private percent = false;
  private readonly s: string;
  constructor(s: string) { this.s = s; }

  end() {
    // Unclosed parentheses close themselves at the very end; anything left over — a stray
    // closing one included — is not an expression.
    if (this.i !== this.s.length) throw new Error("trailing");
  }

  expression(): number {
    let v = this.term();
    for (;;) {
      if (this.eat("+")) { const r = this.term(); v = finite(v + (this.percent ? v * r : r)); }
      else if (this.eat("−")) { const r = this.term(); v = finite(v - (this.percent ? v * r : r)); }
      else return v;
    }
  }

  private term(): number {
    let v = this.unary();
    for (;;) {
      if (this.eat("×")) { v = finite(v * this.unary()); this.percent = false; }
      else if (this.eat("÷")) { v = divide(v, this.unary()); this.percent = false; }
      // 2π, 3(4), 2sin(30): side by side means multiply.
      else if (this.startsPrimary()) { v = finite(v * this.power()); this.percent = false; }
      else return v;
    }
  }

  private unary(): number {
    if (this.eat("−")) return -this.unary();
    return this.power();
  }

  private power(): number {
    const base = this.postfix();
    if (this.eat("^")) {
      const exponent = this.unary();
      const result = finite(power(base, exponent));
      // Percent is a postfix of the exponent, not of the power: 4^50% is 4^0.5, and adding it
      // to something adds 2, not two of the something. A bare unary minus keeps its percent.
      this.percent = false;
      return result;
    }
    return base;
  }

  private postfix(): number {
    let percent = false;
    let v = finite(this.primary());
    for (;;) {
      if (this.eat("²")) { v = finite(v ** 2); percent = false; }
      else if (this.eat("³")) { v = finite(v ** 3); percent = false; }
      else if (this.eat("⁻¹")) { v = divide(1, v); percent = false; }
      else if (this.eat("%")) { v = finite(v / 100); percent = true; }
      else if (this.eat("!")) { v = finite(factorial(v)); percent = false; }
      else { this.percent = percent; return v; }
    }
  }

  /** Signs in front of a root's operand, as the keypad offers them: ∛−8 is ∛(−8), and the root
   * keeps postfix precedence so ∛−8^2 is (∛−8)^2. */
  private signedPostfix(): number {
    let negate = false;
    for (;;) {
      if (this.eat("−")) negate = !negate;
      else if (!this.eat("+")) break;
    }
    const arg = this.postfix();
    return negate ? -arg : arg;
  }

  private primary(): number {
    if (this.eat("(")) return this.group();
    if (this.eat("π")) return Math.PI;
    if (this.eat("√")) return Math.sqrt(this.signedPostfix());
    if (this.eat("∛")) return Math.cbrt(this.signedPostfix());
    for (const name of FUNCTIONS) {
      if (this.s.startsWith(name + "(", this.i)) {
        this.i += name.length + 1;
        return apply(name, this.group());
      }
    }
    if (this.eat("e")) return Math.E;
    const match = /^(\d+\.?\d*|\.\d+)(?:E[+−-]?\d+)?/.exec(this.s.slice(this.i));
    if (!match) throw new Error("expected a number");
    this.i += match[0].length;
    // A second dot makes a new malformed literal, not implicit multiplication: 1.2.3 is invalid.
    if (this.peek() === ".") throw new Error("misplaced decimal separator");
    return finite(Number.parseFloat(match[0].replaceAll("−", "-")));
  }

  /** The inside of a parenthesis; its `)` may still be missing at the end. */
  private group(): number {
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

/**
 * Sine, cosine and their quotient on exact quarter turns: integer degrees are representable, so
 * reducing modulo 360 and snapping the nearest quarter makes cos(90) exactly zero — a pole is
 * undefined, and its representable neighbors keep their large magnitude and correct sign.
 */
function circularDegrees(name: "sin" | "cos" | "tan", angle: number): number {
  const reduced = angle % 360;
  const q = Math.round(reduced / 90);
  const radians = (reduced - q * 90) * RAD;
  const s = Math.sin(radians);
  const c = Math.cos(radians);
  const sine = [s, c, -s, -c][q & 3];
  const cosine = [c, -s, -c, s][q & 3];
  return name === "sin" ? sine : name === "cos" ? cosine : cosine === 0 ? Number.NaN : sine / cosine;
}

function apply(name: (typeof FUNCTIONS)[number], x: number): number {
  switch (name) {
    case "sin": return circularDegrees("sin", x);
    case "cos": return circularDegrees("cos", x);
    case "tan": return circularDegrees("tan", x);
    case "sin⁻¹": return Math.asin(x) / RAD;
    case "cos⁻¹": return Math.acos(x) / RAD;
    case "tan⁻¹": return Math.atan(x) / RAD;
    case "ln": return Math.log(x);
    case "log": return Math.log10(x);
    case "abs": return Math.abs(x);
  }
}

/** Real powers, with rational odd-denominator exponents of negatives kept real: (−8)^(1/3) = −2. */
function power(b: number, e: number): number {
  if (b >= 0 || e === Math.floor(e)) return b ** e;
  // Fractions with denominators up to 1000 are separated by at least 1/(q×1000), so a match is
  // only trusted within one roundoff of the exponent itself: beyond that the floating
  // uncertainty is too large to tell neighbouring candidates apart, and no real is invented.
  const tol = Math.abs(e) * Number.EPSILON;
  for (let q = 3; q <= 999; q += 2) {
    if (tol * q * 1000 >= 0.5) break;
    const p = Math.round(e * q);
    if (p % q !== 0 && Math.abs(e - p / q) <= tol) {
      const mag = (-b) ** e;
      return p % 2 !== 0 ? -mag : mag;
    }
  }
  return Number.NaN;
}

function factorial(n: number): number {
  if (!Number.isInteger(n) || n < 0 || n > 170) return Number.NaN;
  let r = 1;
  for (let k = 2; k <= n; k++) r *= k;
  return r;
}
