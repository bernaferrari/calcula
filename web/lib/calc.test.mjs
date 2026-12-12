import test from "node:test";
import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import { calculate, repeatOperation, evaluate, evaluateWithFeedback, format } from "./calc.ts";

test("the displayed answer cancels exactly without hiding small real differences", () => {
  for (const input of ["√2×√2−2", "(√3)²−3", "0.1+0.2−0.3", "0.3÷0.1−3", "0.1^3−0.001", "23!−25852016738884976640000"]) {
    assert.equal(format(evaluate(input)), "0", input);
  }
  assert.equal(evaluate("0.1+0.2−0.30000000000000001"), -1e-17);
  assert.equal(evaluate("1E−20"), 1e-20);
  assert.equal(evaluate("2.00000000000000001!"), null);
});
test("formatted scientific results remain usable",()=>{for(const n of [1e12,1e-10,-1e12]) {assert.equal(evaluate(format(n)),n);assert.equal(evaluate(format(n)+"+1"),n+1);}});
test("percent follows calculator arithmetic",()=>{for(const [s,n] of [["200+10%",220],["200−10%",180],["200×10%",20],["200+10%×2",200.2],["200+(10%)",200.1]]) assert.equal(evaluate(s),n,s);});
test("tangent poles report undefined",()=>assert.equal(evaluate("tan(90)"),null));
test("odd roots of negative bases stay real",()=>{for(const [s,n] of [["(−8)^(1÷3)",-2],["(−8)^(2÷3)",4],["(−8)^(−1÷3)",-0.5]]) assert.ok(Math.abs(evaluate(s)-n)<1e-9,s);assert.equal(evaluate("(−8)^(1÷2)"),null);});
test("scientific format strips zeros and minus signs",()=>assert.equal(format(-1e-10),"−1E−10"));
test("unary minus after operators",()=>{assert.equal(evaluate("5×−3"),-15);assert.equal(evaluate("2^−3"),0.125);});

test("shared expression contract",()=>{
  const rows = readFileSync(new URL("../../shared/src/androidHostTest/resources/expression-contract.tsv", import.meta.url), "utf8").split("\n").filter((l) => l.trim());
  for (const line of rows) {
    const [expression, expected] = line.split("\t");
    if (expected === "invalid" || expected === "undefined") assert.equal(evaluate(expression), null, expression);
    else {
      const v = evaluate(expression);
      assert.ok(v !== null && Math.abs(v - Number(expected)) < 1e-10, expression + " = " + v + ", expected " + expected);
    }
  }
});
test("format round-trips tiny scientific values",()=>{
  assert.equal(evaluate(format(1.23456789012e-17)), 1.23456789012e-17);
  assert.equal(evaluate(format(123456789012345)), 123456789012000);
});
test("nonfinite intermediates stay undefined",()=>{
  for (const s of ["(1÷0)⁻¹","1E309⁻¹","1÷0⁻¹"]) assert.equal(evaluate(s), null, s);
});

test("evaluateWithFeedback explains failure without guessing",()=>{
  assert.deepEqual(evaluateWithFeedback(""),{value:null,error:null});
  assert.deepEqual(evaluateWithFeedback("1÷2"),{value:0.5,error:null});
  assert.deepEqual(evaluateWithFeedback("1÷0"),{value:null,error:"Cannot divide by zero."});
  assert.deepEqual(evaluateWithFeedback("2÷(1−1)"),{value:null,error:"Cannot divide by zero."});
  assert.deepEqual(evaluateWithFeedback("0⁻¹"),{value:null,error:"Cannot divide by zero."});
  assert.deepEqual(evaluateWithFeedback("√−4"),{value:null,error:"No finite real result."});
  assert.deepEqual(evaluateWithFeedback("1+"),{value:null,error:"Check the expression."});
});

test("trigonometry exact poles and neighbors",()=>{
  assert.equal(evaluate("tan(90)"),null);
  assert.equal(evaluate("tan(90000000000090)"),null);
  assert.equal(evaluate("1÷cos(90)"),null);
  assert.ok(evaluate("sin(180)")===0);
  assert.ok(evaluate("cos(90)")===0);
  const below=evaluate("tan(89.99999999999999)");
  const above=evaluate("tan(90.00000000000001)");
  assert.ok(below!==null&&below>0,"below "+below);
  assert.ok(above!==null&&above<0,"above "+above);
});
test("negative base powers need a genuine odd denominator",()=>{
  assert.equal(evaluate("(−8)^0.0000000001"),null);
  assert.equal(evaluate("(−8)^0.3333333334"),null);
  assert.ok(Math.abs(evaluate("(−8)^((1÷3)×5)")+32)<1e-9);
});

test("fractional results survive arithmetic and a displayed answer", () => {
  for (const input of ["1÷3×3−1", "(1÷3)^3×27−1", "(1÷3)^−3−27", "1÷3+1÷3+1÷3−1", "(−8)^(1÷3)+2"]) {
    assert.equal(evaluate(input), 0, input);
  }
  const { value } = calculate("1÷3");
  const label = format(value);
  assert.equal(calculate(label + "×3", { value, label }).value.toString(), "1");
  assert.equal(calculate(label + "5", { value, label }).value.toString(), label + "5");
  const negative = calculate("−1÷3").value;
  const wrapped = "(" + format(negative) + ")";
  assert.equal(calculate(wrapped + "²×9", { value: negative, label: wrapped }).value.toString(), "1");
  assert.equal(evaluate("(−8)^0.3333333333333333"), null);
  assert.equal(evaluate("(−32)^0.2"), -2);
  assert.equal(evaluate("1E−400"), null);
  assert.equal(evaluate("1E−9999999999999999"), null);
  assert.equal(evaluate("10^−1E20"), null);
});

test("degree functions preserve exact angles and the side of a pole", () => {
  for (const input of ["sin(30)−0.5", "cos(60)−0.5", "tan(45)−1", "sin⁻¹(0.5)−30", "sin(90000000000000000030)−0.5"]) {
    assert.equal(evaluate(input), 0, input);
  }
  assert.ok(evaluate("tan(90.00000000000000001)") < 0);
  assert.ok(evaluate("tan(89.99999999999999999)") > 0);
});

test("the decimal keypad handles the app's scientific and factorial range", () => {
  assert.equal(format(calculate("10^400").value), "1E+400");
  assert.equal(format(calculate("1E−400").value), "1E−400");
  assert.equal(format(calculate("3000!").value), "4.14935960344E+9130");
  assert.equal(calculate("3000!÷2999!").value.toString(), "3000");
  for (const input of ["3001!", "10^10001", "1E−10001"]) assert.equal(calculate(input).value, null);
});

test("repeat equals uses full precision and skips exponent signs and open groups", () => {
  const repeat = (text) => {
    const { value } = calculate(text);
    return repeatOperation(text, { label: format(value), value });
  };
  assert.equal(repeat("5+3").value.toString(), "11");
  assert.equal(repeat("−2^2").value.toString(), "16");
  assert.equal(repeat("1÷3").value.times(9).toNumber(), 1);
  assert.equal(repeat("2×(1+2)+3").value.toString(), "12");
  for (const input of ["√1E−4", "1E+4", "sin(30+1", "√9", "−12"]) assert.equal(repeat(input), null);
});
