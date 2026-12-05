package com.pdfallrounder.app.presentation.ui.paywall

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PaywallScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun trialBannerShownWhenTrialAvailable() {
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = {},
                onRestore = {},
                trialAlreadyStarted = false,
                yearly = PlanPricing(),
                monthly = PlanPricing()
            )
        }

        composeRule.onNodeWithText("Premium").assertIsDisplayed()
        composeRule.onNodeWithText("3-day FREE trial", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Yearly").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Monthly").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Restore purchases").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun trialBannerHiddenWhenTrialAlreadyStarted() {
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = {},
                onRestore = {},
                trialAlreadyStarted = true,
                yearly = PlanPricing(),
                monthly = PlanPricing()
            )
        }

        composeRule.onNodeWithText("3-day FREE trial", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Subscribe Yearly").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Subscribe Monthly").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun backButtonInvokesCallback() {
        var called = false
        composeRule.setContent {
            PaywallScreen(
                onBack = { called = true },
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = {},
                onRestore = {},
                trialAlreadyStarted = false,
                yearly = PlanPricing(),
                monthly = PlanPricing()
            )
        }

        composeRule.onNodeWithContentDescription("Back").performClick()
        assert(called) { "onBack was not invoked" }
    }

    @Test
    fun startTrialButtonInvokesCallback() {
        var called = false
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = { called = true },
                onRestore = {},
                trialAlreadyStarted = false,
                yearly = PlanPricing(),
                monthly = PlanPricing()
            )
        }

        composeRule.onNodeWithText("Start 3-Day Free Trial").performScrollTo().performClick()
        assert(called) { "onStartTrial was not invoked" }
    }

    @Test
    fun yearlySubscribeButtonInvokesCallback() {
        var called = false
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = { called = true },
                onStartTrial = {},
                onRestore = {},
                trialAlreadyStarted = true,
                yearly = PlanPricing(),
                monthly = PlanPricing()
            )
        }

        composeRule.onNodeWithText("Subscribe Yearly").performScrollTo().performClick()
        assert(called) { "onSubscribeYearly was not invoked" }
    }

    @Test
    fun monthlySubscribeButtonInvokesCallback() {
        var called = false
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = { called = true },
                onSubscribeYearly = {},
                onStartTrial = {},
                onRestore = {},
                trialAlreadyStarted = false,
                yearly = PlanPricing(),
                monthly = PlanPricing()
            )
        }

        composeRule.onNodeWithText("Subscribe Monthly").performScrollTo().performClick()
        assert(called) { "onSubscribeMonthly was not invoked" }
    }

    @Test
    fun restoreButtonInvokesCallback() {
        var called = false
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = {},
                onRestore = { called = true },
                trialAlreadyStarted = false,
                yearly = PlanPricing(),
                monthly = PlanPricing()
            )
        }

        composeRule.onNodeWithText("Restore purchases").performScrollTo().performClick()
        assert(called) { "onRestore was not invoked" }
    }

    @Test
    fun introPriceShowsPlayPricesAndComputedDiscount() {
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = {},
                onRestore = {},
                trialAlreadyStarted = true,
                // Values as they would come from Google Play product details.
                yearly = PlanPricing("premium_yearly_discounted", "€24.99", "€49.99", percentOff = 50),
                monthly = PlanPricing("premium_monthly", "€4.99")
            )
        }

        composeRule.onNodeWithText("50% OFF").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("€24.99").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Regular price €49.99").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("€4.99").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Renews automatically at €4.99", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun withoutPlayPricesNoPriceOrDiscountIsInvented() {
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = {},
                onRestore = {},
                trialAlreadyStarted = false,
                yearly = PlanPricing(),
                monthly = PlanPricing()
            )
        }

        composeRule.onAllNodesWithText("Price is shown by Google Play", substring = true)[0]
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("OFF", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("First 500", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("₹", substring = true).assertDoesNotExist()
    }

    @Test
    fun percentOnlyFromComparableRealPrices() {
        // 50% off: 24.99 vs 49.99 (micros), same currency.
        assert(PlanPricing.percent(24_990_000, 49_990_000, sameCurrency = true) == 50)
        // Different currency / missing price / not cheaper → no claim at all.
        assert(PlanPricing.percent(24_990_000, 49_990_000, sameCurrency = false) == null)
        assert(PlanPricing.percent(null, 49_990_000, sameCurrency = true) == null)
        assert(PlanPricing.percent(49_990_000, 49_990_000, sameCurrency = true) == null)
        assert(PlanPricing.percent(59_990_000, 49_990_000, sameCurrency = true) == null)
    }
}
