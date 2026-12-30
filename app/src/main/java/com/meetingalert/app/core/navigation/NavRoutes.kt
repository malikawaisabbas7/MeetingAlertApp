package com.meetingalert.app.core.navigation

sealed class NavRoute(val route: String) {
    data object Onboarding : NavRoute("onboarding")
    data object Auth : NavRoute("auth")
    data object Register : NavRoute("auth/register")
    data object ForgotPassword : NavRoute("auth/forgot_password")
    data object Dashboard : NavRoute("dashboard")
    data object MeetingProfiles : NavRoute("meeting_profiles")
    data object Keywords : NavRoute("keywords/{profileId}") {
        fun createRoute(profileId: String) = "keywords/$profileId"
    }
    data object Alerts : NavRoute("alerts")
    data object History : NavRoute("history")
    data object SessionDetail : NavRoute("history/{sessionId}") {
        fun createRoute(sessionId: String) = "history/$sessionId"
    }
    data object UserProfile : NavRoute("user_profile")
    data object NotificationSettings : NavRoute("notification_settings")
    data object Settings : NavRoute("settings")
    data object Simulator : NavRoute("simulator")
}
