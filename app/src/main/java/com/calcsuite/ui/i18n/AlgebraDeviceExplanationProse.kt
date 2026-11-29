package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.LocalizedText

/**
 * Algebra-local engine prose carriers.
 *
 * The engines keep their canonical English strings byte-for-byte. This mapper
 * only recognises complete engine sentences and returns a stable resource key
 * plus opaque notation/numbers as positional arguments. Unknown shapes keep
 * their English fallback at the Compose seam.
 */
object AlgebraDeviceExplanationProse {

    private fun key(name: String, vararg args: Any): LocalizedText =
        LocalizedText(name, args.toList())

    private val EQUATION_STATIC: Map<String, String> = mapOf(
        "No single value to substitute — any number works" to
            "explain_algebra_equations_linear_check_identity",
        "Any value satisfies the equation" to
            "explain_algebra_equations_quadratic_linear_check_identity",
        "No value satisfies the equation" to
            "explain_algebra_equations_quadratic_linear_check_contradiction",
        "Complex roots are approximate: the square root is irrational (34 significant digits)" to
            "explain_algebra_equations_quadratic_note_complex_approximate",
        "The real roots are approximate (34 significant digits); the displayed values are rounded" to
            "explain_algebra_equations_quadratic_note_real_approximate",
        "The quadratic formula needs a ≠ 0; this equation was solved as a linear one" to
            "explain_algebra_equations_quadratic_linear_note_fallback",
        "D = 0, so the equations are dependent or contradictory" to
            "explain_algebra_equations_system_step_determinant_zero",
        "D ≠ 0, so the two lines cross once: there is exactly one solution" to
            "explain_algebra_equations_system_step_unique",
        "This solver reaches a system when one of the equations can be written as one unknown in terms of the other." to
            "explain_algebra_equations_system_note_substitution_unavailable",
        "Putting it in gives a polynomial of a degree above 2, which this solver does not reach" to
            "explain_algebra_equations_system_step_substitution_degree",
        "The polynomial that comes out is of too high a degree." to
            "explain_algebra_equations_system_note_substitution_degree",
        "Neither unknown can be cancelled out" to
            "explain_algebra_equations_system_step_no_cancel",
        "Subtracting the equations does not leave one unknown" to
            "explain_algebra_equations_system_step_subtract_not_one_unknown",
        "Use substitution: it reaches this system when one equation can be written as one unknown in terms of the other." to
            "explain_algebra_equations_system_note_use_substitution",
        "Subtract the second equation from the first" to
            "explain_algebra_equations_system_step_subtract_first_from_second",
        "Everything cancels, so the equations say the same thing" to
            "explain_algebra_equations_system_step_everything_cancels",
        "It has no real root, so the system has no real solution" to
            "explain_algebra_equations_system_step_no_real_root",
        "The polynomial that comes out has no real root." to
            "explain_algebra_equations_system_note_no_real_root",
    )

    /** Linear, quadratic and two-equation-system working, checks and notes. */
    fun equations(english: String): LocalizedText? {
        DeviceExplanationProse.equations(english)?.let { return it }

        // Linear branches beyond the unique-root route.
        Regex("""^Both sides simplify to the same expression, so the equation is always true$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_linear_step_identity_same")
            }
        Regex("""^Every value of (.+) is a solution \(infinitely many\)$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_linear_step_identity_every", it.groupValues[1])
        }
        Regex("""^The (.+) terms cancel, leaving (.+) = 0$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_linear_step_contradiction_cancel",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^That statement is false, so no value of (.+) can satisfy the equation$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_linear_step_contradiction_false", it.groupValues[1])
            }
        Regex("""^The contradiction (.+) = 0 has no solution$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_linear_check_contradiction", it.groupValues[1])
        }
        Regex("""^Substitution gives (.+) vs (.+); the root is rounded$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_linear_check_rounded",
                it.groupValues[1], it.groupValues[2],
            )
        }

        // Quadratic route.
        Regex("""^Standard form: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_quadratic_step_standard_form", it.groupValues[1])
        }
        Regex("""^Identify a = (.+), b = (.+), c = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_quadratic_step_coefficients",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        Regex("""^Discriminant Δ = b² − 4ac = (.+)² − 4 × (.+) × (.+) = (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_quadratic_step_discriminant",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
                )
            }
        Regex("""^Δ > 0 → two distinct real roots$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_quadratic_step_two_real_roots")
        }
        Regex("""^(.+) = \(−b ± √Δ\) ÷ 2a = \((.+) ± (.+)\) ÷ (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_quadratic_step_real_formula",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
                )
            }
        Regex("""^(.+)₁ = (.+), (.+)₂ = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_quadratic_step_real_values",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
            )
        }
        Regex("""^Δ = 0 → one double root$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_quadratic_step_double_root")
        }
        Regex("""^(.+) = −b ÷ 2a = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_quadratic_step_double_value",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^The two roots coincide: the parabola touches the (.+) axis at one point$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_quadratic_note_double_root", it.groupValues[1])
            }
        Regex("""^Δ < 0 → there is no real root$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_quadratic_step_no_real_root")
        }
        Regex("""^Complex roots: (.+) = −b ÷ 2a ± \(√\(−Δ\) ÷ \|2a\|\)i = (.+) ± (.+)i$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_quadratic_step_complex_roots",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                )
            }
        Regex("""^Substituting (.+) = (.+) gives (.+) ≈ 0$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_quadratic_check_real",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        Regex("""^No real (.+) satisfies the equation$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_quadratic_check_no_real", it.groupValues[1])
        }

        // Quadratic mode's linear fallback.
        Regex("""^The ² coefficient is zero, so the equation is linear: (.+)$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_quadratic_linear_step_fallback", it.groupValues[1])
            }
        Regex("""^Both sides are identical: every value of (.+) is a solution$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_quadratic_linear_step_identity", it.groupValues[1])
            }
        Regex("""^The (.+) terms cancel leaving (.+) = 0, which is false$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_quadratic_linear_step_contradiction",
                    it.groupValues[1], it.groupValues[2],
                )
            }
        Regex("""^(.+) = −\((.+)\) ÷ (.+) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_quadratic_linear_step_value",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
            )
        }
        Regex("""^Substituting (.+) = (.+) gives 0$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_quadratic_linear_check_value",
                it.groupValues[1], it.groupValues[2],
            )
        }

        // System setup and Cramer's rule.
        Regex("""^The system: (.+?)  and  (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_system_step_equations",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Written as a₁(.+?) \+ b₁(.+?) = c₁ and a₂(.+?) \+ b₂(.+?) = c₂: (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_coefficients",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                    it.groupValues[4], it.groupValues[5],
                )
            }
        Regex("""^Written as a₁(.+?) \+ b₁(.+?) = c₁ and a₂(.+?) \+ b₂(.+?) = c₂$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_coefficients_short",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
                )
            }
        Regex("""^The determinant D = a₁b₂ − a₂b₁ = (.+) × (.+) − (.+) × (.+) = (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_determinant",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                    it.groupValues[4], it.groupValues[5],
                )
            }
        Regex("""^The two rows are proportional including the constants, so the equations describe the same line: every point of it is a solution$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_system_step_same_line")
            }
        Regex("""^The equations contradict each other \(a zero row with a non-zero constant, or parallel lines\), so there is no solution$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_system_step_contradiction")
            }
        Regex("""^(.+?) = \(c₁b₂ − c₂b₁\) ÷ D = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_system_step_x",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^(.+?) = \(a₁c₂ − a₂c₁\) ÷ D = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_system_step_y",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Check (.+?) = (.+?), (.+?) = (.+?): the first equation reads (.+) and the second (.+), so both sides agree$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_check_agree",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                    it.groupValues[4], it.groupValues[5], it.groupValues[6],
                )
            }
        Regex("""^Check (.+?) = (.+?), (.+?) = (.+?): the first equation reads (.+) and the second (.+), so the values differ, so the root is rounded$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_check_rounded",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                    it.groupValues[4], it.groupValues[5], it.groupValues[6],
                )
            }

        // Substitution.
        Regex("""^Neither equation can be solved for (.+) on its own, so this method does not reach the system$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_substitution_unavailable",
                    it.groupValues[1],
                )
            }
        Regex("""^Take the first equation and solve it for (.+): (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_system_step_solve_for_y_first",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Take the second equation and solve it for (.+): (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_system_step_solve_for_y_second",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Put that into the first equation, so that only (.+) is left$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_substitute_first",
                    it.groupValues[1],
                )
            }
        Regex("""^Put that into the second equation, so that only (.+) is left$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_substitute_second",
                    it.groupValues[1],
                )
            }
        Regex("""^That gives: (.+) = 0$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_system_step_result", it.groupValues[1])
        }

        // Elimination.
        Regex("""^Multiply the first equation by (.+) so that the (.+) terms are the same$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_multiply_first",
                    it.groupValues[1], it.groupValues[2],
                )
            }
        Regex("""^Subtract the second equation: the (.+) terms cancel, leaving (.+) = 0$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_subtract_second",
                    it.groupValues[1], it.groupValues[2],
                )
            }
        Regex("""^That leaves: (.+) = 0$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_system_step_leaves", it.groupValues[1])
        }

        // Comparison.
        Regex("""^One of the equations cannot be written with (.+) on its own$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_comparison_unavailable",
                    it.groupValues[1],
                )
            }
        Regex("""^The first equation gives (.+) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_system_step_comparison_first",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^The second equation gives (.+) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_system_step_comparison_second",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Equate the two, because they are the same (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_system_step_equate", it.groupValues[1])
        }

        // Shared polynomial finish.
        Regex("""^It is a quadratic: the discriminant is (.+), so (\d+) real roots?$""")
            .matchEntire(english)?.let {
                val count = it.groupValues[2].toInt()
                return key(
                    if (count == 1) "explain_algebra_equations_system_step_quadratic_one"
                    else "explain_algebra_equations_system_step_quadratic_many",
                    it.groupValues[1], count,
                )
            }
        Regex("""^It is a linear equation in (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_equations_system_step_linear", it.groupValues[1])
        }
        Regex("""^Everything cancels except (.+) = 0, which is false for every (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_constant_false",
                    it.groupValues[1], it.groupValues[2],
                )
            }
        Regex("""^Neither equation contains (.+), so (.+) is not determined$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_equations_system_step_y_undetermined",
                    it.groupValues[1], it.groupValues[2],
                )
            }
        Regex("""^Each root of the reduced equation works for every (.+)$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_equations_system_note_y_free", it.groupValues[1])
            }
        Regex("""^(.+) = (.+) gives (.+) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_equations_system_step_solution_pair",
                it.groupValues[1], it.groupValues[2], it.groupValues[3], it.groupValues[4],
            )
        }

        return EQUATION_STATIC[english]?.let { key(it) }
    }

    private val RATIO_STATIC: Map<String, String> = mapOf(
        "The comparison is exact (no tolerance); the decimal values shown are rounded for display" to
            "explain_algebra_ratio_compare_step_exact",
    )

    /** Every ratio working step and the two engine-produced result captions. */
    fun ratio(english: String): LocalizedText? {
        DeviceExplanationProse.ratio(english)?.let { return it }

        Regex("""^Multiply every term by 10\^(\d+) to clear the decimals: (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_ratio_simplify_step_decimals",
                    it.groupValues[1].toInt(), it.groupValues[2],
                )
            }
        Regex("""^Multiply every term of (.+?) by (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_scale_step_multiply",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Equivalent ratio: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_ratio_scale_step_equivalent", it.groupValues[1])
        }
        Regex("""^Sum of the ratio terms: (.+) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_split_step_sum",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Share (\d+) = (.+?) × (.+?) ÷ (.+?) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_split_step_share",
                it.groupValues[1].toInt(), it.groupValues[2], it.groupValues[3],
                it.groupValues[4], it.groupValues[5],
            )
        }
        Regex("""^Round each share down to (\d+) decimal place\(s\) and hand out the (.+) leftover one (.+) at a time$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_ratio_split_step_round",
                    it.groupValues[1].toInt(), it.groupValues[2], it.groupValues[3],
                )
            }
        Regex("""^Shares: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_ratio_split_step_shares", it.groupValues[1])
        }
        Regex("""^Ratio: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_ratio_unknown_step_ratio", it.groupValues[1])
        }
        Regex("""^One ratio unit = (.+?) ÷ (.+?) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_unknown_step_unit",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        Regex("""^Term (\d+) = (.+?) × (.+?) = (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_unknown_step_term",
                it.groupValues[1].toInt(), it.groupValues[2],
                it.groupValues[3], it.groupValues[4],
            )
        }
        Regex("""^(.+?) : (.+?) keeps the ratio (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_unknown_verification",
                it.groupValues[1], it.groupValues[2], it.groupValues[3],
            )
        }
        Regex("""^Simplify both ratios: (.+?) and (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_combine_step_simplify",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^The linking terms are (.+?) and (.+?); their LCM is (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_ratio_combine_step_link",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                )
            }
        Regex("""^Rescale: (.+?) and (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_combine_step_rescale",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Merge through the common term: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_ratio_combine_step_merge", it.groupValues[1])
        }
        Regex("""^Divide by the common divisor (.+?): (.+)$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_ratio_combine_step_divisor",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Combined ratio: (.+)$""").matchEntire(english)?.let {
            return key("explain_algebra_ratio_combine_step_result", it.groupValues[1])
        }
        Regex("""^(.+?) (is smaller than|equals|is greater than) (.+?)  \((.+?) vs (.+?)\)$""")
            .matchEntire(english)?.let {
                val suffix = when (it.groupValues[2]) {
                    "is smaller than" -> "less"
                    "equals" -> "equal"
                    else -> "greater"
                }
                return key(
                    "explain_algebra_ratio_compare_detail_$suffix",
                    it.groupValues[1], it.groupValues[3],
                    it.groupValues[4], it.groupValues[5],
                )
            }
        Regex("""^Compare the values as fractions: (.+?)/(.+?) and (.+?)/(.+?)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_ratio_compare_step_fractions",
                    it.groupValues[1], it.groupValues[2],
                    it.groupValues[3], it.groupValues[4],
                )
            }
        Regex("""^Cross multiply: (.+?) × (.+?) = (.+?) and (.+?) × (.+?) = (.+)$""")
            .matchEntire(english)?.let {
                return key(
                    "explain_algebra_ratio_compare_step_cross",
                    it.groupValues[1], it.groupValues[2], it.groupValues[3],
                    it.groupValues[4], it.groupValues[5], it.groupValues[6],
                )
            }
        return RATIO_STATIC[english]?.let { key(it) }
    }

    private val RANDOM_STATIC: Map<String, String> = mapOf(
        "The minimum was larger than the maximum, so the two bounds were swapped" to
            "explain_algebra_random_note_bounds_swapped",
        "Values come from java.security.SecureRandom (cryptographically strong); the seed is ignored" to
            "explain_algebra_random_note_secure",
        "java.util.Random is not cryptographically secure; turn on the secure option for sensitive use" to
            "explain_algebra_random_note_unseeded",
    )

    /** Random-generator notes embedded in the explanation's ordered steps. */
    fun random(english: String): LocalizedText? {
        Regex("""^All (\d+) values are distinct \(drawn from a (\d+) (value|even value|odd value) pool\)$""")
            .matchEntire(english)?.let {
                val suffix = when (it.groupValues[3]) {
                    "even value" -> "even"
                    "odd value" -> "odd"
                    else -> "any"
                }
                return key(
                    "explain_algebra_random_note_unique_pool_$suffix",
                    it.groupValues[1].toInt(), it.groupValues[2],
                )
            }
        Regex("""^All (\d+) values are distinct$""").matchEntire(english)?.let {
            return key("explain_algebra_random_note_unique", it.groupValues[1].toInt())
        }
        Regex("""^Both endpoints are inclusive: (.+) and (.+) can appear$""").matchEntire(english)?.let {
            return key(
                "explain_algebra_random_note_endpoints",
                it.groupValues[1], it.groupValues[2],
            )
        }
        Regex("""^Values carry exactly (\d+) decimal place\(s\) and both endpoints are inclusive$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_random_note_decimals", it.groupValues[1].toInt())
            }
        Regex("""^Seeded with (.+): the same rules reproduce this exact list \(java.util.Random is not cryptographically secure\)$""")
            .matchEntire(english)?.let {
                return key("explain_algebra_random_note_seeded", it.groupValues[1])
            }
        return RANDOM_STATIC[english]?.let { key(it) }
    }
}
