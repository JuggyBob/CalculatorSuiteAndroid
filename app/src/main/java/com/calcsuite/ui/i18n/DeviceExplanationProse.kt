package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import com.calcsuite.engine.advanced.LocalizedText

/**
 * Device-scoped explanation prose.
 *
 * The engines stay pure: their canonical English fields are never rewritten.
 * This file only recognises the exact shape of an engine-produced sentence and
 * carries a stable resource key plus already-formatted arguments. The Compose
 * render layer resolves the key with a per-item English fallback, so an
 * untranslated locale keeps the original text.
 *
 * Keys routed through [ExplanationRes] (algebra, calculus, advanced and
 * electrical) are resolved with [localizedText]; keys routed through
 * [EngineExplanationRes] (finance, health, datetime, convert) use the existing
 * [localizedEngineText] / [localizedEngineNotes] helpers.
 */
object DeviceExplanationProse {

    private fun key(name: String, vararg args: Any): LocalizedText =
        LocalizedText(name, args.toList())

    // ------------------------------------------------ algebra / equations

    /** An engine-produced linear-equation step or its verification line. */
    fun equations(english: String): LocalizedText? {
        Regex("""^Move every term to the left side: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_linear_step_0", it.groupValues[1])
        }
        Regex("""^Isolate the (.+?) term: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_linear_step_1", it.groupValues[1], it.groupValues[2])
        }
        Regex("""^Divide both sides by (.+?): (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_linear_step_2", it.groupValues[1], it.groupValues[2])
        }
        Regex("""^Substitute back: left side (.+?), right side (.+?) — the root satisfies the equation$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_linear_check", it.groupValues[1], it.groupValues[2])
            }
        return null
    }

    /** The simplification steps of the ratio engine. */
    fun ratio(english: String): LocalizedText? {
        Regex("""^The terms are already integers: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_ratio_simplify_step_0", it.groupValues[1])
        }
        Regex("""^Greatest common divisor of (.+?) is (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_ratio_simplify_step_1", it.groupValues[1], it.groupValues[2])
        }
        Regex("""^Divide every term by (.+?): (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_ratio_simplify_step_2", it.groupValues[1], it.groupValues[2])
        }
        return null
    }

    // --------------------------------------------------------- calculus

    /**
     * Any engine-produced ODE sentence: derivation steps, assumptions,
     * interpretation, verification, failure prose and numerical diagnostics.
     * Only the stable key and the already-formatted arguments cross this seam;
     * the canonical English field stays in the engine and is the fallback.
     */
    fun ode(english: String): LocalizedText? {
        when (english) {
            // Method assumptions (OdeMethod) and the matching assumption notes.
            "The right-hand side splits into a factor of x alone and a factor of y alone." ->
                return key("explain_calculus_ode_method_assumption_separable")
            "The equation is y′ + P(x)·y = Q(x), so an integrating factor exists." ->
                return key("explain_calculus_ode_method_assumption_first_order_linear")
            "The coefficients of the derivatives are constants, so the characteristic equation applies." ->
                return key("explain_calculus_ode_method_assumption_constant_coefficient")
            "M(x,y) + N(x,y)·y′ = 0 has an integrating factor of 1." ->
                return key("explain_calculus_ode_method_assumption_exact")
            "The right-hand side depends only on the ratio y/x, so y = v·x substitutes." ->
                return key("explain_calculus_ode_method_assumption_homogeneous")
            "No closed form was produced, so the solution is stepped forward numerically." ->
                return key("explain_calculus_ode_method_assumption_numerical")
            "The particular solution is only given in quadrature, because the remaining " +
                "integral has no elementary antiderivative." ->
                return key("explain_calculus_ode_linear_assumption_quadrature")
            "The particular solution was produced by undetermined coefficients." ->
                return key("explain_calculus_ode_assumption_undetermined")
            "No particular solution was produced, so the answer covers the homogeneous " +
                "solution only." ->
                return key("explain_calculus_ode_constant_assumption_homogeneous_only")
            "The equation is exact, so the two sides can be integrated directly." ->
                return key("explain_calculus_ode_exact_assumption")
            "The equation is exact, so the two sides are the partial derivatives of a potential." ->
                return key("explain_calculus_ode_exact_assumption_potential")
            "The derivative coefficient contains no y, so the potential is linear in y." ->
                return key("explain_calculus_ode_exact_assumption_linear")
            "The right-hand side depends only on y/x." ->
                return key("explain_calculus_ode_homogeneous_assumption")
            "The solution is approximated, not solved exactly." ->
                return key("explain_calculus_ode_numerical_assumption_approximated")

            // Fixed derivation sentences.
            "Put the equation in the standard form y′ + P(x)·y = Q(x)." ->
                return key("explain_calculus_ode_linear_step_standard")
            "Multiplying the equation by μ turns the left-hand side into the derivative of " +
                "μ·y, because (μ·y)′ = μ·y′ + μ′·y = μ·(y′ + P·y)." ->
                return key("explain_calculus_ode_linear_step_multiplying")
            "Integrating gives μ·y = ∫ μ·Q dx + C, so y = (∫ μ·Q dx + C) ÷ μ." ->
                return key("explain_calculus_ode_linear_step_integrating")
            "The equation has constant coefficients, so the homogeneous solution comes from the " +
                "characteristic equation." ->
                return key("explain_calculus_ode_constant_step_intro")
            "The right-hand side is zero, so the equation is homogeneous and the general " +
                "solution is the answer." ->
                return key("explain_calculus_ode_constant_step_zero_rhs")
            "No particular solution could be produced for this forcing term, so only the " +
                "homogeneous solution is given." ->
                return key("explain_calculus_ode_constant_step_no_particular")
            "The conditions could not be solved for the constants." ->
                return key("explain_calculus_ode_constant_step_conditions_failed")
            "The equation is exact: the mixed partials agree, so no integrating factor is needed." ->
                return key("explain_calculus_ode_exact_step_intro")
            "The mixed partials agree, ∂M/∂y = ∂N/∂x, so the equation is exact and " +
                "a potential Φ with ∂Φ/∂x = M and ∂Φ/∂y = N exists." ->
                return key("explain_calculus_ode_exact_step_partials")
            "The potential was differentiated and compared with M and N." ->
                return key("explain_calculus_ode_exact_verification_what")
            "The right-hand side depends only on the ratio y/x, so the equation is homogeneous." ->
                return key("explain_calculus_ode_homogeneous_step_intro")
            "That gives x·dv/dx = 0, so v is constant and y = C·x." ->
                return key("explain_calculus_ode_homogeneous_step_constant")
            // Numerical method descriptions are enum fields; the same names are
            // already translated as tools_calculus_ode_numerical_method_desc_*.
            "Each step takes the slope at the current point and moves in a straight line." ->
                return key("explain_calculus_ode_numerical_step_desc_euler")
            "Predict with Euler, then correct using the slope at the predicted point." ->
                return key("explain_calculus_ode_numerical_step_desc_heun")
            "Combines four slope estimates per step, which is far more accurate for the same work." ->
                return key("explain_calculus_ode_numerical_step_desc_rk4")
            "Euler's method uses y₁ = y₀ + h·f(x₀, y₀): take the slope at the current point " +
                "and move in a straight line for one step." ->
                return key("explain_calculus_ode_numerical_step_euler")
            "Heun's method predicts with Euler and then corrects: y₁ = y₀ + h·(k₁ + k₂)/2, " +
                "where k₁ is the slope at the current point and k₂ the slope at the predicted point." ->
                return key("explain_calculus_ode_numerical_step_heun")
            "RK4 combines four slope estimates per step — at the start, at the midpoint " +
                "(twice) and at the end — and combines them with the weights 1, 2, 2, 1." ->
                return key("explain_calculus_ode_numerical_step_rk4")
            "The right-hand side is not defined at the starting point, so the method cannot start." ->
                return key("explain_calculus_ode_numerical_step_undefined_start")
            "  the predicted point leaves the region where the equation is defined" ->
                return key("explain_calculus_ode_numerical_step_predicted_out", "  ")
            "  the intermediate points leave the region where the equation is defined" ->
                return key("explain_calculus_ode_numerical_step_intermediate_out", "  ")
            "The numerical solution is not representable" ->
                return key("explain_calculus_ode_numerical_overflow")
            "The expression is nested too deeply No steps were taken." ->
                return key("explain_calculus_ode_numerical_step_too_deep")

            // Interpretation and limitation prose.
            "The homogeneous part is the motion the equation would have without any forcing " +
                "term; the particular part is the response to the forcing term." ->
                return key("explain_calculus_ode_constant_interpretation")
            "The left-hand side is the derivative of a potential function, so the solution is a " +
                "level curve of that potential." ->
                return key("explain_calculus_ode_exact_interpretation")
            "The constant is not determined unless a condition is given, and the condition would " +
                "have to be applied to the implicit form." ->
                return key("explain_calculus_ode_exact_limitation")
            "No particular solution was produced, so the constant stays arbitrary." ->
                return key("explain_calculus_ode_exact_limitation_arbitrary")
            "Every straight line through the origin is a solution." ->
                return key("explain_calculus_ode_homogeneous_interpretation_lines")
            "The solution curves are the straight lines of a family whose shape is set by the " +
                "ratio in the equation." ->
                return key("explain_calculus_ode_homogeneous_interpretation_family")
            "This is an approximation, not an exact solution. The values are the best the chosen " +
                "method can give at the step size used; halving the step brings them closer to " +
                "the true solution." ->
                return key("explain_calculus_ode_numerical_interpretation")
            "A numerical solution is only as good as its step size and method." ->
                return key("explain_calculus_ode_numerical_limitation")
            "The solution was differentiated and the result compared with the right-hand side " +
                "of the equation at several points." ->
                return key("explain_calculus_ode_verification_what")
            "The solution was differentiated and checked against the equation " +
                "and every initial condition." ->
                return key("explain_calculus_ode_verification_what_conditions")

            // Unsupported-equation prose.
            "No implemented method applies to this equation." ->
                return key("explain_calculus_ode_failure_none")
            "This first-order equation is not separable, not linear in y, and not of the " +
                "constant-coefficient form, so no implemented method applies to it." ->
                return key("explain_calculus_ode_failure_first_order")
            "The numerical route will still solve this initial value problem, stepping the " +
                "solution forward from the starting point." ->
                return key("explain_calculus_ode_failure_suggestion")
        }

        // Separable derivation steps and the constant-solution note.
        Regex("""^The right-hand side separates: (.+)\.$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_separable_step_0", it.groupValues[1])
        }
        Regex("""^Dividing by (.+?) and multiplying by dx gives the separated equation dy ÷ .+? = (.+?)·dx\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_separable_step_1", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^Integrating both sides: (.+?), so (.+)\.$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_separable_step_2", it.groupValues[1], it.groupValues[2])
        }
        Regex("""^Dividing by (.+?) loses the constant solutions where it is zero\. Those are y = (.+?), and they are solutions of the original equation as well\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_separable_step_3", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^The right-hand side is a product of a factor of (.+?) alone and a factor of (.+?) alone\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_separable_limitation_0", it.groupValues[1], it.groupValues[2])
            }

        // Steps whose prose wraps notation, kept as positional arguments.
        // The explicit-form variant is tested first so its trailing clause is
        // not swallowed by the additive constant.
        Regex("""^Using y\(([^)]*)\) = (.+?): C = (.+?) at ([^ ]+) − (.+?) at ([^ ]+) = (.+?), which is (.+?) in the explicit form below\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_separable_step_using_explicit",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                    it.groupValues[4], it.groupValues[5], it.groupValues[6],
                    it.groupValues[7], it.groupValues[8],
                )
            }
        Regex("""^Using y\(([^)]*)\) = (.+?): C = (.+?) at ([^ ]+) − (.+?) at ([^ ]+) = (.+?)\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_separable_step_using",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                    it.groupValues[4], it.groupValues[5], it.groupValues[6], it.groupValues[7],
                )
            }
        Regex("""^  P\(x\) = (.+)$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_linear_step_p", "  ", it.groupValues[1])
        }
        Regex("""^  Q\(x\) = (.+)$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_linear_step_q", "  ", it.groupValues[1])
        }
        Regex("""^The integrating factor is μ\(x\) = e\^\(∫P dx\) = e\^\((.+)\)\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_linear_step_integrating_factor", it.groupValues[1])
            }
        Regex("""^A particular solution is y_p = (.+)\.$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_linear_step_particular", it.groupValues[1])
        }
        Regex("""^Using y\((.+?)\) = (.+?): C = \((.+?) − (.+?)\) ÷ (.+?) = (.+?)\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_linear_step_using",
                    // The template reuses %2 for the left numerator; the
                    // solver now prints the solved value as a sixth field.
                    it.groupValues[1], it.groupValues[2], it.groupValues[4],
                    it.groupValues[5], it.groupValues[6],
                )
            }
        Regex("""^The remaining integral ∫ e\^\((.+?)\)·(.+?) dx has no elementary antiderivative, so the solution is given in this form\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_linear_step_quadrature", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^The equation is linear in (.+?), so an integrating factor exists\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_linear_assumption", it.groupValues[1])
            }
        Regex("""^Characteristic equation: (.+) = 0$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_constant_step_char", it.groupValues[1])
        }
        Regex("""^Its roots are (.+)\.$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_constant_step_roots", it.groupValues[1])
        }
        Regex("""^That gives the homogeneous solution y_h = (.+)\.$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_constant_step_homogeneous", it.groupValues[1])
        }
        Regex("""^A particular solution by undetermined coefficients is y_p = (.+)\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_constant_step_particular", it.groupValues[1])
            }
        Regex("""^After subtracting the particular solution's derivatives, the conditions give (.+?) equation\(s\) for (.+?) constant\(s\), solved to give (.+?)\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_constant_step_conditions_adjusted",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                )
            }
        Regex("""^The conditions give (.+?) equation\(s\) for (.+?) constant\(s\), solved to give (.+?)\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_constant_step_conditions",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                )
            }
        Regex("""^Writing it as M dx \+ N dy = 0 with M = (.+?) and N = (.+?),$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_exact_step_write", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^the solution is ∫M dx \+ ∫N dy = C, that is (.+?) \+ (.+?) = C\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_exact_step_solution", it.groupValues[1], it.groupValues[2])
            }
        // The corrected exact path builds the potential of a0·y − F = ... and
        // then isolates y; its sentences carry the M, N and potential notation.
        Regex("""^The standard form is (.+?)·y′ \+ (.+?)·y = F, so M = a0·y − F = (.+?) and N = a1 = (.+?)\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_exact_step_standard",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
                )
            }
        Regex("""^N contains no y, so Φ = (.+?)·y \+ q\(x\)\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_exact_step_potential", it.groupValues[1])
            }
        Regex("""^Putting y = 0 in F leaves (.+?), so q\(x\) = −∫F\(x,0\) dx = (.+?)\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_exact_step_q", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^The level curves are (.+?)·y \+ \((.+?)\) = C, hence (.+)\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_exact_step_levels",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                )
            }
        Regex("""^Using y\(([^)]*)\) = (.+?): C = N\(x₀\)·y₀ \+ q\(x₀\) = (.+?) = (.+?)\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_exact_step_using",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
                )
            }
        Regex("""^Largest potential residual: (.+)$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_exact_verification_detail", it.groupValues[1])
        }
        Regex("""^Substitute y = v·x, so y′ = v \+ x·dv/dx and the equation becomes x·dv/dx = (.+?)·v \+ (.+?) − v\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_homogeneous_step_substitute", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^Separating gives dv ÷ \(\((.+?) − 1\)·v \+ (.+?)\) = dx ÷ x\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_homogeneous_step_separating", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^Integrating and solving for y gives (.+)\.$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_homogeneous_step_integrate", it.groupValues[1])
        }

        // Numerical route: worked steps, diagnostics and comparison.
        Regex("""^The right-hand side is f\((.+?), (.+?)\) = (.+)\.$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_numerical_step_rhs", it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }
        Regex("""^The first step, from x = (.+?) with y = (.+?):$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_numerical_step_first", it.groupValues[1], it.groupValues[2])
        }
        Regex("""^  k₁ = f\((.+?), (.+?)\) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_calculus_ode_numerical_step_k1", "  ",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        // The two- and four-slope update lines match the simpler Euler shape
        // too, so the more specific patterns must be tried first.
        Regex("""^  predicted y = (.+?) gives k₂ = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_calculus_ode_numerical_step_predicted",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^  y₁ = (.+?) \+ (.+?)·\((.+?) \+ (.+?)\)/2 = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_calculus_ode_numerical_step_heun_y1", "  ",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4], it.groupValues[5],
            )
        }
        Regex("""^  y₁ = (.+?) \+ (.+?)/6·\(k₁ \+ 2k₂ \+ 2k₃ \+ k₄\) = (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_numerical_step_rk4_y1", "  ",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                )
            }
        Regex("""^  k₁ = (.+?), k₂ = (.+?), k₃ = (.+?), k₄ = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_calculus_ode_numerical_step_rk4_k", "  ",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
            )
        }
        Regex("""^  y₁ = (.+?) \+ (.+?)·(.+?) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_calculus_ode_numerical_step_euler_y1", "  ",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
            )
        }
        Regex("""^Reaching (.+?) from (.+?) would take (.+?) steps, which is more than the tool will run \(max (.+?)\)\. No steps were taken\.$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_numerical_refused_steps",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
                )
            }
        Regex("""^No closed form was produced: (.+)$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_numerical_step_no_closed_form", it.groupValues[1])
        }
        Regex("""^The method is (.+?), which is (.+?) order accurate\.$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_numerical_assumption_method", it.groupValues[1], it.groupValues[2])
        }
        Regex("""^Largest change between consecutive steps: (.+?)\. This is a rough guide to the resolution of the answer, not a guaranteed error bound\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_numerical_error_indicator", it.groupValues[1])
            }
        Regex("""^Compared with the known solution, the largest error over the interval is (.+?)\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_numerical_comparison", it.groupValues[1])
            }
        Regex("""^Largest ODE residual: (.+?); Largest initial-condition residual: (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_calculus_ode_verification_detail_conditions",
                    it.groupValues[1], it.groupValues[2],
                )
            }
        Regex("""^Largest residual over the points checked: (.+)$""").matchEntire(english)?.let {
            return key("explain_calculus_ode_verification_detail", it.groupValues[1])
        }

        // Interpretations that name the variables, and order-dependent failures.
        Regex("""^The solution describes how (.+?) changes with (.+?) for the separated equation, together with any constant solutions that were lost when the two sides were divided\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_separable_interpretation", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^The solution describes how (.+?) changes with (.+?) for a linear equation: the homogeneous part is the decay or growth set by the equation, and the particular part is the response to the forcing term\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_linear_interpretation", it.groupValues[1], it.groupValues[2])
            }
        Regex("""^This is a (.+?)th order equation whose coefficients are not all constants, so the characteristic equation does not apply, and no other implemented method covers it\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_failure_order_nonconstant", it.groupValues[1])
            }
        Regex("""^This is a (.+?)th order equation with constant coefficients, but the particular solution could not be produced, so no closed form is given\.$""")
            .matchEntire(english)?.let {
                return key("explain_calculus_ode_failure_order_constant", it.groupValues[1])
            }
        return null
    }

    // -------------------------------------------------------- electrical

    /** The two check formulas ElectricalExplanationL10n.check() could not reach. */
    fun electricalFormula(english: String): LocalizedText? = when (english) {
        "Σ V drops = V of the source" -> key("explain_electrical_series_check_drops_formula")
        "Σ P = P of the source" -> key("explain_electrical_common_check_powers_formula")
        "R = (first digit × 10 + second digit) × 10ⁿ" ->
            key("explain_electrical_colour_resistance_formula")
        else -> null
    }

    /** The RC value rows "63 % of 12 V" / "99 % of 12 V"; notation stays literal. */
    fun rcRowValue(english: String): LocalizedText? {
        Regex("""^(\d+(?:\.\d+)?) % of (\d+(?:\.\d+)?) V$""").matchEntire(english)?.let {
            return key("explain_electrical_common_rc_value_row", it.groupValues[1], it.groupValues[2])
        }
        return null
    }

    /** Engine validation messages shown as an InfoNote or an error caption. */
    fun electricalError(english: String): LocalizedText? = when (english) {
        "The third band is the multiplier." -> key("explain_electrical_error_third_band_multiplier")
        else -> null
    }

    // ------------------------------------------------------------ finance

    /** The two adding-direction tax steps. */
    fun taxStep(english: String): LocalizedText? {
        Regex("""^tax = (.+?) × (.+?)% = (.+)$""").matchEntire(english)?.let {
            return key("explain_finance_tax_step_tax", it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }
        Regex("""^gross = (.+?) \+ (.+?) = (.+)$""").matchEntire(english)?.let {
            return key("explain_finance_tax_step_gross", it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }
        return null
    }

    // ------------------------------------------------------------- health

    /** BMI validation messages shown in ResultCard's error slot. */
    fun validation(english: String): LocalizedText? = when (english) {
        "Height must be between 50 cm and 250 cm" ->
            key("explain_health_bmi_validation_height_range")
        "Height must be greater than zero" ->
            key("explain_health_bmi_validation_height_positive")
        else -> null
    }
}

/**
 * Resolve engine-produced prose whose keys live in [ExplanationRes].
 * A missing translation keeps the exact English item at the same index.
 */
@Composable
fun localizedDeviceNotes(english: List<String>, resolve: (String) -> LocalizedText?): List<String> {
    val resolved = english.map { localizedText(resolve(it), null) }
    return ExplanationFallback.mergeResolved(english, resolved)
}

/** Resolve one engine-produced sentence whose key lives in [ExplanationRes]. */
@Composable
fun localizedDeviceString(english: String, resolve: (String) -> LocalizedText?): String =
    localizedText(resolve(english), null) ?: english
