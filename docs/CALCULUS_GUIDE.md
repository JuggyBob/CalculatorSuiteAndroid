# Calculus Guide

The calculus tools take **one expression** and run a piece of mathematics on it, showing the working for each. There are fourteen of them — derivatives, integrals, limits, Taylor and Maclaurin, summations and products, infinite series, roots, extrema, the function graph, differential equations, multivariable calculus, Fourier analysis, complex analysis and partial differential equations — and they all share the expression language described below.

Nine of these tools — Derivatives, Integrals, Limits, Taylor & Maclaurin, Summations & Products, Infinite Series, Roots, Extrema & Optimization and Function Graphing — share eight expandable **analysis panels**: Definition, Formula, Conditions, Method, Step-by-step work, Interpretation, Verification and Limitations. They now render through the shared `ExplainerCard` / `ExplanationCards` accordion: one normal-width card with hairline dividers and one section open at a time.

> **This guide is deliberately specific about limits.** Some of the symbolic engine's boundaries produce surprising results, and a document that glossed over them would be worse than useless. Everything in [Limitations](#9-limitations--read-this) is verified against the code.

---

## 1. The expression language

The calculus tools have **their own parser**, separate from the scientific calculator's. The two do not share syntax, and the scientific calculator's functions and angle modes are *not* available here.

### Grammar

```
expression := term (('+' | '−') term)*
term       := factor (('*' | '×' | '·' | '/' | '÷') factor)*
factor     := ('−' | '+')? postfix ('^' factor)?   // right-associative
unary      := ('−' | '+')? postfix
postfix    := primary ('!')*
primary    := number | constant | name '(' args ')' | name | '(' expression ')'
```

### Numbers and operators

- Scientific notation: `1e-3`, `2.5E10`
- Both minus signs are accepted: `-` and `−` (U+2212), and `–` (en dash)
- `^` is right-associative: `2^3^2` = `2^9` = 512
- Implicit multiplication: `2x`, `3(x+1)`, `2sin(30)`, `2π`
- Postfix `!` is the factorial

### Constants

| Names | Meaning |
|---|---|
| `pi`, `π`, `p` | π |
| `e` | Euler's number |
| `tau`, `τ` | 2π |
| `phi`, `φ` | Golden ratio |

### Functions

| Group | Functions |
|---|---|
| Trigonometric | `sin` `cos` `tan` `csc` `sec` `cot` `asin` `acos` `atan` `atan2(y,x)` |
| Hyperbolic | `sinh` `cosh` `tanh` `asinh` `acosh` `atanh` |
| Logarithms | `ln` `log` `log2` |
| Exponential | `exp` |
| Roots | `sqrt` `cbrt` `root(x, n)` |
| Rounding | `abs` `sign` `floor` `ceil` `round` |
| Other | `min` `max` `fact` |

**The tools always work in radians.** There is no degree mode here — convert explicitly with `deg(x)` and `rad(x)` if you need to.

### One field, fourteen tools

Each tool opens with its operation preselected: type `f(x)` and press **Calculate**.

---

## 2. Symbolic or numerical?

Each tool is explicit about which is which. This distinction matters when reading a result.

| Operation | Method | Marked `≈`? |
|---|---|---|
| Derivative | **Symbolic** (chain, product, quotient, power, sum rules) | No |
| Partial derivative | **Symbolic** | No |
| Indefinite integral | **Symbolic** (pattern-matched) | No |
| Definite integral | **Numerical** — adaptive Simpson, tolerance ~1e-13 | **Yes** |
| Limit | Direct substitution, else **numerical** one-sided evaluation at h = 1e-4 | Usually |
| Infinite series | **Exact closed form** when geometric, else a finite partial sum | Only for a partial sum |
| Taylor / Maclaurin | **Symbolic** — repeated differentiation, each simplified | No |
| Σ and Π | **Exact** for integers via `BigInteger`/exact decimal accumulation | No |
| Roots | **Numerical** — 2000-sample sign scan, then bisection to 1e-12 | **Yes** |
| Extrema | **Symbolic** f′, exact f″ where available, otherwise a central difference | No |
| Differential equation | **Numerical** — classical RK4 | **Yes** |

An unprefixed result is exact. A `≈` result names its method in the panel beneath it.

---

## 3. Derivative (`d/dx`)

Enter `x^2 + 3x` → **Derivative** gives:

```
d/dx (x^2 + 3x)
2x + 3
Sum/difference rule: differentiate each term separately.
```

**Differentiate with respect to** sets the variable (default `x`).

**Checks at a point** — give a value and the tool reports `f(x)`, `f′(x)`, and the central-difference estimate. When they agree it says so. This is a genuine independent check: the numeric derivative is computed from your original function, not from the symbolic answer.

**Partial derivatives** — add a second variable and it holds the other fixed.

**Which functions differentiate symbolically:** `sin` `cos` `tan` `asin` `acos` `atan` `sinh` `cosh` `tanh` `ln` `log` `log2` `exp` `sqrt` `cbrt` `abs`. Anything else becomes `NaN` internally, which surfaces as the tool declining to produce a symbolic derivative.

### Worked examples

| Input | Operation | Result |
|---|---|---|
| `x^2 + 3x` | derivative | `2x + 3` |
| `sin(x)` | derivative | `cos(x)` |
| `x^3 - 5/2^1/10` | derivative | `3x^2` |

---

## 4. Integral (`∫`)

### Indefinite

Pattern-matched against a fixed set of forms, with sums and differences decomposed. When nothing matches, the tool says so rather than guessing.

Recognised: constants, `x`, `−f`, `1·f`, `c·xⁿ`, `xⁿ`, `1/x` → `ln`, `sin(v)`, `cos(v)`, `exp(v)`, and sums/differences of any of those.

| Input | Result |
|---|---|
| `x^2` | `x^3 ÷ 3 + C` |
| `3x^2` | `x^3 + C` |
| `0.5x^3` | `x^4 ÷ 8 + C` |
| `1/x` | `ln\|x\| + C` |
| `x^3 - 5/2^1/10` | `x^4 ÷ 4 − 0.25x + C` |
| `7/3` | `2.3333333333...x + C` |

The `+ C` is the constant of integration and is always shown.

### Definite

Enter **Lower limit a** and **Upper limit b**. The tool first tries the exact antiderivative; when it has one it uses it, otherwise it falls back to adaptive Simpson and marks the result `≈`.

| Input | Limits | Result |
|---|---|---|
| `sin(x)` | 0, π | ≈ 2 |
| `x^2` | 0, 3 | `9` (exact) |

**Errors:** *"The integrand has a singularity inside the interval, or is not defined there"* when the function is undefined anywhere between the limits.

---

## 5. Limit (`lim`)

**`x approaches`** takes a number, or `Infinity` / `-Infinity`. **Approach** selects *Both sides*, *From right* or *From left*.

The tool substitutes directly where that is defined. At a removable singularity it evaluates one-sided at h = 1e-4 and averages when both sides are requested — and **rejects the limit as not existing** when the two sides differ by more than 1e-2 relative.

| Input | Point | Result |
|---|---|---|
| `sin(x)/x` | 0 | ≈ 1 |
| `(x^2-4)/(x-2)` | 2 | ≈ 4 |

---

## 6. Series, Taylor and Σ/Π

### Infinite series (`Σ∞`)

Enter **First index k** and **Last index k**. For a geometric `r^k` the tool gives a **closed form** and a convergence verdict (converges iff `|r| < 1`). Otherwise it sums a finite partial sum, capped at 5000 terms.

| Input | Verdict |
|---|---|
| `0.5^k` | Converges |
| `2^k` | Diverges |

### Taylor / Maclaurin (`T`)

**Centre a** and **Order** (0–12). Each derivative is computed symbolically and simplified, then evaluated at the centre.

The tool prints the centre value and every coefficient, including the zeros:

| Input | Centre | Order | Output |
|---|---|---|---|
| `e^x` | 0 | 6 | `1`, `1`, `0.5`, `0.1666...`, `0.0416...`, `0.0083...`, `0.00138...` |
| `x^3 - 5/2^1/10` | 0 | 6 | `f(a) = -0.25`, then `0`, `0`, `1`, `0`, `0`, `0` |

That last row is worth reading twice. The expression is a polynomial of degree 3, so **every derivative of order 4 and above is exactly zero**, and the tool now says `0` rather than claiming the derivative is undefined. It distinguishes three cases properly:

- a derivative that is **exactly zero** → reported as `0`
- a derivative that is **genuinely undefined** at the centre → reported as undefined
- a derivative that **exists but cannot be differentiated symbolically that many times** → reported as such

A genuine singularity is still caught: `lim`/`T` of `1/x` at `x = 0` reports that the function is not defined there.

### Σ and Π (`Σ Π`)

**From k** and **To k**. The index is inferred: the variable you named if it appears in the expression, otherwise the first variable that does. So `Σ` of `k` while the screen's variable is `x` still uses `k` as the index.

| Input | Range | Result |
|---|---|---|
| `k` | 1 … 10 | `55` |
| `k` | 1 … 5 (product) | `120` |

---

## 7. Roots, extrema, ODEs and the graph

### Roots (`= 0`)

Enter **Search from** and **Search to**. The tool scans for sign changes and bisects each bracket to 1e-12. Roots that touch the axis without changing sign are found too.

| Input | Interval | Result |
|---|---|---|
| `x^2 - 4` | 0 … 3 | `-2`, `2` |
| `x^3 - x` | wide | `-1`, `0`, `1` |

Roots are numerical, so they carry `≈`.

### Extrema (`f′=0`)

Enter **Interval from** and **Interval to**. The tool finds where f′ = 0 and classifies each point using the exact second derivative where it can compute one.

| Input | Interval | Result |
|---|---|---|
| `x^2 - 4x` | 0 … 3 | `x = 2`, `f(x) = −4`, **Local minimum** |

### Differential equation (`y′`)

Solves `dy/dx = f(x, y)` with classical RK4.

**x₀**, **y₀**, **Step size h**, **Steps** (1–10000).

| Equation | x₀ | y₀ | h | Steps | Result |
|---|---|---|---|---|---|
| `y` | 0 | 1 | 0.05 | 100 | at x = 5, y ≈ 148.413 (the true value is e⁵ ≈ 148.413) |

The first few steps are listed so you can see the method working, and the result is marked `≈`.

### Graph (`plot`)

**What it does:**

- Plots `f` over the current window
- **Drag to pan**
- **Pinch to zoom about the point you touch**
- **Show f′** overlays the derivative
- **Show area** shades between **Shade area from a** and **Shade area to b**
- **Reset view** returns to the default window (x and y from −10 to 10)
- A fullscreen toggle expands the plot

Three pills summarise the current view state: whether `f` is shown, whether `f′` is shown, and whether the area is shaded.

Implementation notes that explain its behaviour:

- The plot is a Compose `Canvas` with clipping enabled, so the curve cannot paint over surrounding text.
- Sampling is `widthPx / 1.5` steps, clamped to between 120 and 900, and points with `|y| ≥ 1e12` are dropped so a near-singularity does not flatten the curve.
- The window span is clamped between 1e-4 and 1e7, so you can zoom in but not past a degenerate view.
- Shading uses 240 steps.

---

## 8. The four tools added in 2.0.0

### Multivariable Calculus

The multivariable tool runs on the same expression engine, but knows which variables it is looking at, so it can put the multiplication signs in itself: `3xy` is read as `3*x*y` rather than as one long name.

It offers the partial derivative of any order, the mixed partial, the gradient, the directional derivative with an optional normalisation, the Jacobian, the Hessian, the divergence, the curl, the Laplacian, the critical points with the second-derivative test, and the double, triple and line integrals.

The picture is two views of the same function: a rotatable surface, and a contour map with the gradient vectors drawn on it. The level curves are traced with the marching-squares rule, so they follow the true contours, and the arrows have a fixed length on the screen.

The integrals are numerical, over a rectangle, a box or a parametric curve. The critical points are found by scanning, so a saddle in a narrow region may be missed.

### Fourier Analysis

Two routes, kept apart: the **Fourier series** of a function, and the **discrete transform** of a list of samples.

The series takes `f(x) =`, a variable, a period and a number of harmonics. The coefficients are found by numerical integration with a fixed rule and enough panels, so a fast oscillation is not missed, and the number of panels follows the number of harmonics. The constant term is the mean of the function, even when no harmonics are asked for. The function and its approximation are drawn together.

The transform takes a list of samples and gives each bin's frequency.

The coefficients are estimates, not exact values.

### Complex Analysis

Complex arithmetic in the polar and exponential forms, the evaluation of complex functions, a numerical Cauchy’Riemann check, contour integrals and residues, with an interactive complex plane.

The principal square root and the principal logarithm take the principal branch, and the principal cube root is chosen by argument rather than by its imaginary part. The contour integral and the residue are numerical estimates — the limit is taken along a few directions — and the Cauchy’Riemann check is a local numerical check, not a proof of analyticity.

### Partial Differential Equations

The heat and wave equations along a rod, and Laplace’s and Poisson’s equations over a square, all by finite differences.

The stability condition is checked **before** anything is computed, and the tool refuses a step that would make the numbers grow. The two-dimensional route relaxes the grid until the values stop changing, and the field is drawn as a colour map whose colours follow the accent colour you have chosen.

The field is drawn as a bitmap at the canvas resolution, at no more than one pixel per cell, so a dense grid no longer stalls the picture. In a profiling run janky frames fell from 29.91% to 22.22%, the 90th-percentile frame from 34 ms to 22 ms, and the worst frame from 101 ms to 34 ms.

The boundary of the two-dimensional equations is a single expression used on all four sides, so the textbook "hot along the top, cold elsewhere" cannot be written directly.

## 9. Limitations — read this

The symbolic engine is a **pattern matcher with exact rules**, not a computer algebra system. Its boundaries are real:

### Integration

**An indefinite integral can be returned as "exact" when it is not.** The power rule is applied to a power's base *as written*, without the chain factor. So:

| Input | Returned | Correct? |
|---|---|---|
| `sin(x)^2` | `sin(x)^3 ÷ 3 + C`, labelled **"found exactly"** | **No** — the right answer is `x/2 − sin(2x)/4 + C` |
| `exp(x)^2` | similarly | **No**, for the same reason |

For any power whose base is not the integration variable, **use the definite integral**, which is computed numerically and labelled `≈`.

Conversely, some simple things are rejected:

| Input | Result | Note |
|---|---|---|
| `2/x` | "No elementary antiderivative" | Should be `2·ln\|x\| + C`; the log rule only fires when the numerator is exactly `1` |
| `tan(x)` | "No elementary antiderivative" | Correct — the antiderivative involves a logarithm, not an elementary power form |

`sin`, `cos` and `exp` are only recognised when their argument is exactly the integration variable.

### Roots, extrema and the graph ignore your variable name

All three evaluate against a hard-coded `x`. If you change **Differentiate with respect to** to `t`, differentiation follows it, but root finding, extrema and the graph do not.

### Symbolic differentiation coverage

`sec`, `csc`, `cot`, `floor`, `ceil`, `round`, `sign`, `root`, `atan2`, `min`, `max` and `fact` have no symbolic rule. They evaluate numerically where the operation supports it, and otherwise decline.

### Not implemented

Symbolic root-finding for cubics or quartics; implicit-equation solving; indefinite integrals of anything not in the pattern list; series arithmetic beyond the geometric closed form. Complex analysis, the Fourier engine, the differential equation solver and the finite-difference PDE solver are separate engines with their own limits.

---

## 10. Conventions & Help

Each tool's own **Conventions & Help** panel contains the symbol table, the full syntax, a per-operation explanation and worked examples. It sits at the bottom of the screen, as do the eight analysis panels, and both are hidden while a calculus tool is expanded to fullscreen, so the plot gets the whole screen.

---

## 11. Related tools

| Tool | When to use it instead |
|---|---|
| [Scientific calculator](USER_GUIDE.md#5-the-scientific-calculator) | Plain arithmetic and trig with degree support and memory keys |
| [Equations](FEATURES_AND_TOOLS.md#equations-algebraequations) | Linear, quadratic and 2×2 systems solved **exactly** with fractions, not scanned numerically |
| [Average](FEATURES_AND_TOOLS.md#average-algebraaverage) | Series arithmetic is not attempted; compute finite sums here |
| [Inequalities](FEATURES_AND_TOOLS.md#inequalities-algebrainequalities) | Solving an inequality, or a system of them, with the solution set and the region |
| [Advanced mathematics](FEATURES_AND_TOOLS.md#9-advanced-mathematics--3-tools) | Measure theory, topology and functional analysis, where the calculus tools stop |

---

## Related documentation

- [Features and tools](FEATURES_AND_TOOLS.md) — all 66 tools; the shared explanation-card format is described in its introduction
- [User guide](USER_GUIDE.md) — navigation, settings, errors
- [Roadmap](../ROADMAP.md) — the limitations above are tracked as outstanding work
- [Architecture](ARCHITECTURE.md) — how the engine is built
