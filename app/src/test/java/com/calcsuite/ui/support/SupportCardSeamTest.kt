package com.calcsuite.ui.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure JVM seam guards for the GitHub "star the repo" support card.
 *
 * These read the real Kotlin and resource sources so the stable tags, whole-card
 * accessibility, drawable, allow-listed URL and localized keys cannot silently
 * regress. No device, emulator or Compose test runner is involved.
 */
class SupportCardSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun cardSource(): String {
        val source = File(sourceRoot(), "ui/components/SupportProjectCard.kt").readText()
        val start = source.indexOf("fun GitHubStarCard(")
        assertTrue("GitHubStarCard must exist", start >= 0)
        return source.substring(start)
    }

    @Test
    fun cardHasStableTagsAndAWholeCardAccessibleClick() {
        val card = cardSource()
        assertTrue("card test tag moved or disappeared", card.contains(".testTag(\"github_support_card\")"))
        assertTrue("button test tag moved or disappeared", card.contains(".testTag(\"star_repo_button\")"))
        assertTrue("the whole card must be tappable", card.contains(".clickable("))
        assertTrue(
            "a clear content description must come from a localized resource",
            card.contains("val cardDescription = stringResource(R.string.support_github_card_cd)"),
        )
        assertTrue(
            "the card semantics must announce that description",
            card.contains(".semantics { contentDescription = cardDescription }"),
        )
        assertTrue(
            "the click must announce the localized button label",
            card.contains("onClickLabel = buttonLabel"),
        )
    }

    @Test
    fun bothCardHitsUseOnlyTheAllowListedRepositoryUrl() {
        val card = cardSource()
        val opener = "openSupportUrl(context, GITHUB_REPO_URL)"
        assertEquals(
            "both the card and its button must use the existing URI opener",
            2,
            card.split(opener).size - 1,
        )
        assertTrue("the card must not build its own intent", !card.contains("Intent("))
        val links = File(sourceRoot(), "ui/support/SupportLinks.kt").readText()
        assertTrue(
            "the exact repository URL must stay allow-listed",
            links.contains("const val GITHUB_REPO_URL = \"https://github.com/JuggyBob/CalculatorSuiteAndroid\""),
        )
    }

    @Test
    fun drawableAndLocalizedKeysExistInEveryValuesDirectory() {
        assertTrue(
            "the GitHub mark drawable is missing",
            File(resRoot(), "drawable/ic_github.xml").isFile,
        )
        val keys = listOf(
            "support_github_title",
            "support_github_body",
            "support_github_button",
            "support_github_card_cd",
        )
        for (locale in listOf(null, "de", "fr", "it", "ja", "ru", "zh")) {
            val dir = if (locale == null) "values" else "values-$locale"
            val strings = File(resRoot(), "$dir/strings_support.xml").readText()
            for (key in keys) {
                assertTrue("$dir is missing $key", strings.contains("name=\"$key\""))
            }
        }
    }

    @Test
    fun supportPageShowsTheYouTubeCardAndTheGitHubCard() {
        val page = File(sourceRoot(), "ui/screens/SupportPage.kt").readText()
        assertTrue("the YouTube card must stay on the Support page", page.contains("SupportProjectCard()"))
        assertTrue("the GitHub card must be on the Support page", page.contains("GitHubStarCard()"))
    }
}
