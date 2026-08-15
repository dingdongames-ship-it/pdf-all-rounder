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
                onClaimFirst500 = {},
                onRestore = {},
                trialAlreadyStarted = false,
                isEligibleForDiscount = false,
                first500PromoAvailable = false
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
                onClaimFirst500 = {},
                onRestore = {},
                trialAlreadyStarted = true,
                isEligibleForDiscount = false,
                first500PromoAvailable = false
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
                onClaimFirst500 = {},
                onRestore = {},
                trialAlreadyStarted = false,
                isEligibleForDiscount = false,
                first500PromoAvailable = false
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
                onClaimFirst500 = {},
                onRestore = {},
                trialAlreadyStarted = false,
                isEligibleForDiscount = false,
                first500PromoAvailable = false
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
                onClaimFirst500 = {},
                onRestore = {},
                trialAlreadyStarted = true,
                isEligibleForDiscount = false,
                first500PromoAvailable = false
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
                onClaimFirst500 = {},
                onRestore = {},
                trialAlreadyStarted = false,
                isEligibleForDiscount = false,
                first500PromoAvailable = false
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
                onClaimFirst500 = {},
                onRestore = { called = true },
                trialAlreadyStarted = false,
                isEligibleForDiscount = false,
                first500PromoAvailable = false
            )
        }

        composeRule.onNodeWithText("Restore purchases").performScrollTo().performClick()
        assert(called) { "onRestore was not invoked" }
    }

    @Test
    fun firstTimeDiscountShows90OffYearlyAnd70OffMonthly() {
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = {},
                onClaimFirst500 = {},
                onRestore = {},
                trialAlreadyStarted = false,
                isEligibleForDiscount = true,
                first500PromoAvailable = false
            )
        }

        composeRule.onNodeWithText("90% OFF").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("₹510.00/year").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("70% OFF").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("₹297.00/month").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Introductory offer for first-time users", substring = true)[0].assertIsDisplayed()
    }

    @Test
    fun first500PromoShowsFreeClaimAndInvokesCallback() {
        var claimed = false
        composeRule.setContent {
            PaywallScreen(
                onBack = {},
                onSubscribeMonthly = {},
                onSubscribeYearly = {},
                onStartTrial = {},
                onClaimFirst500 = { claimed = true },
                onRestore = {},
                trialAlreadyStarted = false,
                isEligibleForDiscount = true,
                first500PromoAvailable = true
            )
        }

        composeRule.onNodeWithText("100% OFF - First 500 users", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Claim 100% OFF - Free")[0].performScrollTo().performClick()
        assert(claimed) { "onClaimFirst500 was not invoked" }
    }
}
