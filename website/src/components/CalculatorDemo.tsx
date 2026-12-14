import { useEffect, useMemo, useState } from "react";

/**
 * A working miniature of CalcSuite's calculator preview behavior:
 * ordinary expressions evaluate synchronously (same frame), incomplete
 * ones keep the last good value, overflow reads "Too large".
 */

function evaluate(expr: string): number | null {
  const normalized = expr
    .replaceAll("×", "*")
    .replaceAll("÷", "/")
    .replaceAll("−", "-")
    .replace(/([0-9.]+)%/g, "($1/100)");
  if (!/^[0-9+\-*/(). ]+$/.test(normalized)) return null;
  try {
    const value = Function("return (" + normalized + ")")() as unknown;
    return typeof value === "number" ? value : null;
  } catch {
    return null;
  }
}

function format(value: number): string {
  if (!Number.isFinite(value)) return "Too large";
  if (Math.abs(value) >= 1e21 || (Math.abs(value) < 1e-9 && value !== 0)) {
    const parts = value.toExponential(6).split("e");
    const mantissa = parts[0].replace(/\.?0+$/, "");
    return mantissa + "e" + parts[1];
  }
  return String(Number(value.toPrecision(12)));
}

const KEYS: string[][] = [
  ["C", "⌫", "%", "÷"],
  ["7", "8", "9", "×"],
  ["4", "5", "6", "−"],
  ["1", "2", "3", "+"],
  ["±", "0", ".", "="],
];

export default function CalculatorDemo() {
  const [expr, setExpr] = useState("12+34");
  const [committed, setCommitted] = useState(false);
  const [kept, setKept] = useState<string | null>(null);

  const value = useMemo(() => evaluate(expr), [expr]);
  const overflow = value !== null && !Number.isFinite(value);
  const computed = value === null ? null : overflow ? "Too large" : format(value);

  // Keep the last good preview while the expression is incomplete.
  const preview = computed ?? (committed ? null : kept);
  const showPreview = preview !== null && committed === false && preview !== expr;

  function press(key: string) {
    setCommitted(false);
    if (key === "C") {
      setExpr("");
      setKept(null);
      return;
    }
    if (key === "⌫") {
      setExpr((e) => e.slice(0, -1));
      return;
    }
    if (key === "=") {
      if (computed !== null && computed !== "Too large") {
        setExpr(computed.replaceAll(",", ""));
        setCommitted(true);
      }
      return;
    }
    if (key === "±") {
      setExpr((e) => (e.startsWith("−") ? e.slice(1) : "−" + e));
      return;
    }
    setExpr((e) => e + key);
  }

  // Remember the last successful preview for incomplete states.
  useEffect(() => {
    if (computed !== null && computed !== "Too large") setKept(computed);
  }, [computed]);

  return (
    <div className="demo-card" aria-label="Interactive calculator demo">
      <div className="demo-display">
        <div className="demo-expr">{expr === "" ? "0" : expr}</div>
        <div
          className={
            "demo-preview" +
            (committed ? " committed" : "") +
            (preview === "Too large" ? " overflow" : "")
          }
        >
          {showPreview ? preview : "\u00A0"}
        </div>
      </div>
      <div className="demo-keys">
        {KEYS.flat().map((key) => (
          <button
            key={key}
            type="button"
            className={
              "demo-key" +
              (key === "=" ? " eq" : "") +
              (key === "C" ? " danger" : "") +
              (["÷", "×", "−", "+", "%"].includes(key) ? " op" : "")
            }
            aria-label={key === "⌫" ? "Backspace" : key === "±" ? "Toggle sign" : key}
            onClick={() => press(key)}
          >
            {key}
          </button>
        ))}
      </div>
      <p style={{ marginTop: 14, fontSize: "0.85rem", color: "var(--faint)" }}>
        A working miniature — the real app evaluates the same way, in the same frame.
      </p>
    </div>
  );
}