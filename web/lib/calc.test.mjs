import {readFileSync} from "node:fs";
import {stripTypeScriptTypes} from "node:module";
import test from "node:test";
import assert from "node:assert/strict";
const source = stripTypeScriptTypes(readFileSync(new URL("./calc.ts", import.meta.url), "utf8"), {mode:"strip"});
const {evaluate,evaluateWithFeedback,format} = await import("data:text/javascript;base64," + Buffer.from(source).toString("base64"));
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
